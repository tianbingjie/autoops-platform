package com.company.ops.user.service;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.common.exception.ApiException;
import com.company.ops.user.dto.ResourceScopeRequest;
import com.company.ops.user.dto.ResourceScopeResponse;
import com.company.ops.user.entity.ResourceScope;
import com.company.ops.user.entity.ScopeType;
import com.company.ops.user.entity.User;
import com.company.ops.user.repository.ResourceScopeRepository;
import com.company.ops.user.repository.UserRepository;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResourceScopeService {
    private final ResourceScopeRepository repository; private final UserRepository userRepository;
    public ResourceScopeService(ResourceScopeRepository repository,UserRepository userRepository){this.repository=repository;this.userRepository=userRepository;}

    @Transactional(readOnly=true)
    public ScopeGrant grant(String username, boolean unrestricted){
        if(unrestricted)return ScopeGrant.all();
        List<ResourceScope> scopes=repository.findByUserUsername(username);
        Set<String> business=new TreeSet<>(),tags=new TreeSet<>();Set<AssetEnvironment> environments=new java.util.HashSet<>();
        for(ResourceScope scope:scopes){switch(scope.getScopeType()){
            case BUSINESS_UNIT->business.add(scope.getScopeValue());case TAG->tags.add(scope.getScopeValue());
            case ENVIRONMENT->{try{environments.add(AssetEnvironment.valueOf(scope.getScopeValue()));}catch(IllegalArgumentException ignored){}}
        }}
        return new ScopeGrant(false,business,environments,tags);
    }
    public void assertAllowed(String username,boolean unrestricted,List<Asset> assets){
        ScopeGrant grant=grant(username,unrestricted);
        if(!grant.unrestricted()&&assets.stream().anyMatch(asset->!grant.matches(asset)))
            throw new ApiException(HttpStatus.FORBIDDEN,"任务包含超出当前用户资产范围的目标");
    }
    public void assertAssetAllowed(String username, boolean unrestricted, Asset asset) {
        ScopeGrant grant = grant(username, unrestricted);
        if (!grant.unrestricted() && !grant.matches(asset)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "资产超出当前用户的数据范围");
        }
    }
    @Transactional public List<ResourceScopeResponse> replace(Long userId, ResourceScopeRequest request){
        User user=userRepository.findById(userId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"用户不存在"));
        repository.deleteByUserId(userId);repository.flush();
        return repository.saveAll(request.scopes().stream().map(item->new ResourceScope(user,item.type(),item.value())).toList())
                .stream().map(ResourceScopeResponse::from).toList();
    }
    @Transactional(readOnly=true) public List<ResourceScopeResponse> list(String username){return repository.findByUserUsername(username).stream().map(ResourceScopeResponse::from).toList();}

    public record ScopeGrant(boolean unrestricted,Set<String> businessUnits,Set<AssetEnvironment> environments,Set<String> tags){
        static ScopeGrant all(){return new ScopeGrant(true,Set.of(),Set.of(),Set.of());}
        public boolean matches(Asset asset){return businessUnits.contains(asset.getBusinessUnit())||environments.contains(asset.getEnvironment())||asset.getTags().stream().anyMatch(tags::contains);}
    }
}
