package com.timeblock.git.service;

import java.io.IOException;
import org.eclipse.jgit.lib.Repository;

/** Bare repository storage addressed by opaque identifiers. Callers never see filesystem paths. */
public interface RepositoryStorage {
    void create(String key, String defaultBranch) throws IOException;

    /** The caller closes the returned repository. */
    Repository open(String key) throws IOException;

    void fork(String sourceKey, String newKey) throws IOException;

    void delete(String key) throws IOException;
}
