package com.company.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.ops.access.*;
import com.company.ops.asset.entity.*;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.common.exception.ApiException;
import com.company.ops.monitoring.*;
import com.company.ops.workorder.*;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ProductionFeaturesTests {
    @Autowired AssetRepository assets;
    @Autowired TemporaryAccessService access;
    @Autowired MaintenanceWindowService maintenance;
    @Autowired AlertService alerts;
    @Autowired AlertEvaluationService evaluation;
    @Autowired WorkOrderService workOrders;

    @Test
    void productionTerminalRequiresApprovedActiveGrant() {
        Asset asset = productionAsset("ACCESS");
        assertThatThrownBy(() -> access.assertTerminalAllowed(asset, "operator-a", false))
                .isInstanceOf(ApiException.class).hasMessageContaining("临时访问授权");
        var request = access.create(new CreateAccessRequest(asset.getId(), Instant.now(),
                Instant.now().plusSeconds(3600), "紧急排查生产服务", "INC-100"), "operator-a", "127.0.0.1");
        access.review(request.id(), new ReviewAccessRequest(true, "批准一小时访问", request.version()),
                "manager-b", "127.0.0.1");
        assertThatCode(() -> access.assertTerminalAllowed(asset, "operator-a", false)).doesNotThrowAnyException();
    }

    @Test
    void maintenanceWindowBlocksOrdinaryJobsTargets() {
        Asset asset = productionAsset("MAINT");
        maintenance.create(new CreateMaintenanceWindowRequest("数据库维护", MaintenanceScopeType.ASSET,
                asset.getId().toString(), Instant.now().minusSeconds(60), Instant.now().plusSeconds(3600),
                "计划内补丁", "CHG-200"), "manager", "127.0.0.1");
        assertThatThrownBy(() -> maintenance.assertAssetsAvailable(java.util.List.of(asset)))
                .isInstanceOf(ApiException.class).hasMessageContaining("维护窗口");
    }

    @Test
    void firingAlertCanCreateIncidentWithSlaTimeline() {
        Asset asset = productionAsset("ALERT");
        alerts.createRule(new CreateAlertRuleRequest("测试内存告警-" + asset.getId(),
                AlertMetric.MEMORY_USED_PERCENT, AlertOperator.GREATER_OR_EQUAL, 90d, 0,
                AlertSeverity.CRITICAL, null, null, true, false), "manager", "127.0.0.1");
        evaluation.evaluate(asset, new AlertEvaluationService.SshProbeResultView(
                AssetAvailability.HEALTHY, Instant.now(), 12L, 0.5, 96d, 40d));
        var page = alerts.events(AlertStatus.FIRING, AlertSeverity.CRITICAL, asset.getId(),
                PageRequest.of(0, 10));
        assertThat(page.content()).hasSize(1);
        var incident = alerts.createIncident(page.content().get(0).id(), "operator", "127.0.0.1");
        assertThat(incident.type()).isEqualTo(WorkOrderType.INCIDENT);
        assertThat(incident.status()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(incident.slaDueAt()).isAfter(Instant.now());
        assertThat(incident.events()).extracting(WorkOrderResponse.Event::action).contains("CREATE");
    }

    @Test
    void changeRequiresDifferentApproverAndHasTimeline() {
        Asset asset = productionAsset("CHANGE");
        var order = workOrders.create(new CreateWorkOrderRequest(WorkOrderType.CHANGE,
                WorkOrderPriority.HIGH, "升级反向代理", "滚动升级并验证健康检查", "ops-b",
                Set.of(asset.getId()), Instant.now().plusSeconds(60), Instant.now().plusSeconds(3600),
                Instant.now().plusSeconds(7200), null), "ops-a", "127.0.0.1");
        assertThatThrownBy(() -> workOrders.approve(order.id(), true,
                new WorkOrderActionRequest("self", order.version()), "ops-a", "127.0.0.1"))
                .isInstanceOf(ApiException.class).hasMessageContaining("不能审批自己的变更");
        var approved = workOrders.approve(order.id(), true,
                new WorkOrderActionRequest("窗口与回滚方案已核对", order.version()), "manager-b", "127.0.0.1");
        assertThat(approved.status()).isEqualTo(WorkOrderStatus.APPROVED);
        assertThat(approved.events()).extracting(WorkOrderResponse.Event::action).containsExactly("CREATE", "APPROVE");
    }

    private Asset productionAsset(String suffix) {
        String token = suffix + System.nanoTime();
        return assets.saveAndFlush(new Asset("TEST-" + token, ("host-" + token + ".internal").toLowerCase(),
                "10.250." + Math.floorMod(token.hashCode(), 200) + "." + (10 + Math.floorMod(token.hashCode(), 200)),
                22, "Linux", "9", AssetEnvironment.PRODUCTION, AssetCriticality.IMPORTANT,
                AssetStatus.ONLINE, "platform", "ops", "test-dc", null, "test", Set.of("test")));
    }
}
