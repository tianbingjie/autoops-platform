package com.company.ops.asset.importer.service;

import com.company.ops.common.exception.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;

final class AssetCsvParser {
    private AssetCsvParser() {
    }

    static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (quoted) {
                if (current == '"') {
                    if (index + 1 < text.length() && text.charAt(index + 1) == '"') {
                        value.append('"');
                        index++;
                    } else {
                        quoted = false;
                    }
                } else {
                    value.append(current);
                }
            } else if (current == '"' && value.length() == 0) {
                quoted = true;
            } else if (current == ',') {
                row.add(value.toString());
                value.setLength(0);
            } else if (current == '\n' || current == '\r') {
                if (current == '\r' && index + 1 < text.length() && text.charAt(index + 1) == '\n') index++;
                row.add(value.toString());
                value.setLength(0);
                if (!row.stream().allMatch(String::isBlank)) rows.add(List.copyOf(row));
                row.clear();
            } else {
                value.append(current);
            }
        }
        if (quoted) throw new ApiException(HttpStatus.BAD_REQUEST, "CSV 存在未闭合的引号");
        row.add(value.toString());
        if (!row.stream().allMatch(String::isBlank)) rows.add(List.copyOf(row));
        return rows;
    }
}
