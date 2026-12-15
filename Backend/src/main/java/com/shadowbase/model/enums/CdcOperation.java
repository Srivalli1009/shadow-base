package com.shadowbase.model.enums;

public enum CdcOperation {
    INSERT,
    UPDATE,
    DELETE,
    READ;

    public static CdcOperation fromDebeziumOp(String op) {
        if (op == null) {
            return READ;
        }
        return switch (op.toLowerCase()) {
            case "c" -> INSERT;
            case "u" -> UPDATE;
            case "d" -> DELETE;
            default -> READ;
        };
    }
}
