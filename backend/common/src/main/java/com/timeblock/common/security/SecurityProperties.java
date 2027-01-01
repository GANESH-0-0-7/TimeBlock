package com.timeblock.common.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("timeblock.security")
public class SecurityProperties {
    private String jwtSecret;
    private String internalKey;
    /** Ant patterns that anonymous users may GET. */
    private List<String> publicGet = new ArrayList<>();
    /** Ant patterns open for every method. */
    private List<String> publicAny = new ArrayList<>();

    public String getJwtSecret() { return jwtSecret; }
    public void setJwtSecret(String v) { jwtSecret = v; }
    public String getInternalKey() { return internalKey; }
    public void setInternalKey(String v) { internalKey = v; }
    public List<String> getPublicGet() { return publicGet; }
    public void setPublicGet(List<String> v) { publicGet = v; }
    public List<String> getPublicAny() { return publicAny; }
    public void setPublicAny(List<String> v) { publicAny = v; }
}
