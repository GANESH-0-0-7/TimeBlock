package com.timeblock.git.service;

import com.timeblock.common.exception.ApiException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.util.FileUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FileSystemStorage implements RepositoryStorage {
    private final Path root;

    public FileSystemStorage(@Value("${timeblock.git.data-dir}") String dataDir) throws IOException {
        this.root = Path.of(dataDir, "repositories").toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    /** Only canonical UUIDs are accepted, which rules out path traversal. */
    private File directory(String key) {
        String canonical;
        try {
            canonical = UUID.fromString(key).toString();
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Invalid repository identifier");
        }
        if (!canonical.equals(key)) throw ApiException.badRequest("Invalid repository identifier");
        return root.resolve("repository-" + canonical + ".git").toFile();
    }

    @Override
    public void create(String key, String defaultBranch) throws IOException {
        File dir = directory(key);
        if (dir.exists()) throw ApiException.conflict("Repository storage already exists");
        try (Git git = Git.init().setBare(true).setDirectory(dir).setInitialBranch(defaultBranch).call()) {
            var config = git.getRepository().getConfig();
            config.setBoolean("core", null, "logallrefupdates", true);
            config.save();
        } catch (GitAPIException e) {
            throw new IOException("Could not initialise repository", e);
        }
    }

    @Override
    public Repository open(String key) throws IOException {
        File dir = directory(key);
        if (!new File(dir, Constants.HEAD).isFile()) throw ApiException.notFound("Repository storage is missing");
        return new FileRepositoryBuilder().setGitDir(dir).setBare().setMustExist(true).build();
    }

    @Override
    public void fork(String sourceKey, String newKey) throws IOException {
        File source = directory(sourceKey);
        File target = directory(newKey);
        if (target.exists()) throw ApiException.conflict("Repository storage already exists");
        try (Repository origin = open(sourceKey);
             Git clone = Git.cloneRepository().setBare(true).setCloneAllBranches(true)
                     .setURI(source.toURI().toString()).setDirectory(target).call()) {
            // The fork must not remember the physical location of its source.
            var config = clone.getRepository().getConfig();
            config.unsetSection("remote", "origin");
            config.save();
            String head = origin.getBranch();
            if (head != null) clone.getRepository().updateRef(Constants.HEAD).link(Constants.R_HEADS + head);
        } catch (GitAPIException e) {
            throw new IOException("Could not fork repository", e);
        }
    }

    @Override
    public void delete(String key) throws IOException {
        File dir = directory(key);
        FileUtils.delete(dir, FileUtils.RECURSIVE | FileUtils.RETRY | FileUtils.SKIP_MISSING);
    }
}
