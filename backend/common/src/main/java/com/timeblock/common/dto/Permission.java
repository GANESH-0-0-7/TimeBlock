package com.timeblock.common.dto;

public enum Permission {
    NONE, READ, WRITE, ADMIN;

    public boolean atLeast(Permission other) { return ordinal() >= other.ordinal(); }
}
