package com.steel.product.trading.bulkupload;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Builds the JSON fields of a material (specs, weights, processes) from plain sheet columns, as the Add screen does. */
final class MaterialRowMapper {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String[] PLAIN = { "displayName", "itemCode", "itemHsnCode", "itemGrade", "category",
            "subCategory", "manufacturerName", "brandName" };

    private MaterialRowMapper() {
    }

    static Map<String, String> importValues(Map<String, String> row) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String field : PLAIN) {
            if (row.containsKey(field)) {
                values.put(field, row.get(field));
            }
        }
        // Item name = Display Name - Category - Sub Category, same as materialItemName() on the screen.
        values.put("itemName", Stream.of(row.get("displayName"), row.get("category"), row.get("subCategory"))
                .filter(part -> part != null).collect(Collectors.joining(" - ")));
        values.put("canBeProcessed", "Yes".equals(row.get("canBeProcessed")) ? "yes" : "no");

        ArrayNode processes = MAPPER.createArrayNode();
        if (row.containsKey("applicableProcesses")) {
            for (String name : row.get("applicableProcesses").split(",")) {
                if (!name.trim().isEmpty()) {
                    processes.add(name.trim());
                }
            }
        }
        values.put("applicableProcesses", processes.toString());

        ObjectNode specs = MAPPER.createObjectNode();
        spec(specs, row, "thickness", "MM");
        spec(specs, row, "length", "meter");
        spec(specs, row, "nb", "MM");
        spec(specs, row, "od", "MM");
        specs.putArray("customParameters");
        values.put("technicalSpecs", specs.toString());

        ArrayNode weights = MAPPER.createArrayNode();
        weight(weights, row, "kgPerPc", "KG_PER_PC");
        weight(weights, row, "kgPerMeter", "KG_PER_METER");
        weight(weights, row, "kgPerMt", "KG_PER_MT");
        values.put("unitWeights", weights.toString());
        return values;
    }

    private static void spec(ObjectNode specs, Map<String, String> row, String key, String defaultUnit) {
        if (row.containsKey(key)) {
            specs.putObject(key).put("value", new BigDecimal(row.get(key)))
                    .put("unit", row.getOrDefault(key + "Unit", defaultUnit));
        }
    }

    private static void weight(ArrayNode weights, Map<String, String> row, String key, String basis) {
        if (row.containsKey(key)) {
            weights.addObject().put("value", new BigDecimal(row.get(key))).put("basis", basis).put("active", true);
        }
    }
}
