package com.company.ops.runner.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

public record RunnerReportRequest(boolean succeeded, boolean canceled,
                                  Integer exitCode, @Size(max = 4000) String outputExcerpt,
                                  @Size(max = 200) List<@Valid RunnerHostResultRequest> hostResults) {
}
