package com.company.ops.asset.importer.dto;

import java.util.List;
import java.util.Map;

public record AssetImportRowPreview(int rowNumber, Map<String, String> values, List<String> errors) {
    public boolean valid() {
        return errors.isEmpty();
    }
}
