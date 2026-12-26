package com.steel.product.trading.bulkupload;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * One column of a bulk upload sheet. The same definition builds the Excel template and checks the uploaded file,
 * so the two cannot drift apart. Every rule returns the cleaned value or throws IllegalArgumentException.
 */
public final class BulkUploadColumn {
    private static final int DEFAULT_LENGTH = 255;

    private final String field;
    private final String label;
    private final boolean required;
    private final String rule;
    private final String example;
    private final List<String> options;
    private final UnaryOperator<String> cleaner;

    private BulkUploadColumn(String field, String label, boolean required, String rule, String example,
            List<String> options, UnaryOperator<String> cleaner) {
        this.field = field;
        this.label = label;
        this.required = required;
        this.rule = rule;
        this.example = example;
        this.options = options;
        this.cleaner = cleaner;
    }

    /** The same column, but it must be filled in every row. */
    BulkUploadColumn required() {
        return new BulkUploadColumn(field, label, true, rule, example, options, cleaner);
    }

    static BulkUploadColumn text(String field, String label, String example) {
        return text(field, label, example, DEFAULT_LENGTH, "Text, up to " + DEFAULT_LENGTH + " characters");
    }

    static BulkUploadColumn text(String field, String label, String example, int maxLength, String rule) {
        return new BulkUploadColumn(field, label, false, rule, example, Collections.emptyList(), value -> {
            if (value.length() > maxLength) {
                throw new IllegalArgumentException("must be at most " + maxLength + " characters");
            }
            return value;
        });
    }

    static BulkUploadColumn pattern(String field, String label, String example, String rule, String regex) {
        return new BulkUploadColumn(field, label, false, rule, example, Collections.emptyList(), value -> {
            String clean = value.toUpperCase();
            if (!clean.matches(regex)) {
                throw new IllegalArgumentException("must be: " + rule);
            }
            return clean;
        });
    }

    static BulkUploadColumn phone(String field, String label, String example) {
        return pattern(field, label, example, "10-digit number, without +91", "\\d{10}");
    }

    static BulkUploadColumn pincode() {
        return pattern("pincode", "Pin Code", "560001", "6-digit number", "[1-9]\\d{5}");
    }

    static BulkUploadColumn gstin(String field) {
        return pattern(field, "GST Number", "29ABCDE1234F1Z5", "Valid 15-character GSTIN",
                "[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][0-9A-Z]Z[0-9A-Z]");
    }

    static BulkUploadColumn decimal(String field, String label, String example) {
        return pattern(field, label, example, "Number, 0 or more (e.g. 12.5)", "\\d{1,9}(\\.\\d{1,6})?");
    }

    /** One or more addresses separated by comma or semicolon, as on the customer screen. */
    static BulkUploadColumn email() {
        return new BulkUploadColumn("emailId", "Email", false, "Valid email address", "accounts@example.com",
                Collections.emptyList(), value -> {
                    if (value.length() > 199) {
                        throw new IllegalArgumentException("must be at most 199 characters");
                    }
                    for (String address : value.split("[,;]", -1)) {
                        if (!address.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
                            throw new IllegalArgumentException("must be a valid email address");
                        }
                    }
                    return value;
                });
    }

    /** A dropdown in the template; the typed text may differ in upper / lower case. */
    static BulkUploadColumn choice(String field, String label, String... options) {
        List<String> allowed = Collections.unmodifiableList(Arrays.asList(options));
        return new BulkUploadColumn(field, label, false, "Choose from the list: " + String.join(", ", allowed),
                allowed.get(0), allowed, value -> allowed.stream().filter(option -> option.equalsIgnoreCase(value))
                        .findFirst().orElseThrow(() -> new IllegalArgumentException(
                                "must be one of: " + String.join(", ", allowed))));
    }

    static BulkUploadColumn state(List<String> names, UnaryOperator<String> lookup) {
        return new BulkUploadColumn("state", "State", false, "Choose the state from the list", "Karnataka", names,
                value -> {
                    String name = lookup.apply(value);
                    if (name == null) {
                        throw new IllegalArgumentException("is not a valid Indian state");
                    }
                    return name;
                });
    }

    String clean(String value) {
        return cleaner.apply(value);
    }

    public String getField() {
        return field;
    }

    public String getLabel() {
        return label;
    }

    public boolean isRequired() {
        return required;
    }

    public String getRule() {
        return rule;
    }

    public String getExample() {
        return example;
    }

    public List<String> getOptions() {
        return options;
    }
}
