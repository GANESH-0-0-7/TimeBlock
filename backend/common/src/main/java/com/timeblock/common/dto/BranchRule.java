package com.timeblock.common.dto;

public record BranchRule(String pattern, boolean requirePullRequest, int requiredApprovals, boolean allowForcePush) {
    /** Exact match, or prefix match when the pattern ends with '*'. */
    public boolean matches(String branch) {
        return pattern.endsWith("*") ? branch.startsWith(pattern.substring(0, pattern.length() - 1)) : pattern.equals(branch);
    }
}
