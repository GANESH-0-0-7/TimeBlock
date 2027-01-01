package com.timeblock.git.security;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.AuthClient.TokenIdentity;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import feign.FeignException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authenticates and authorises every Git Smart HTTP request with a personal access token. */
public class GitAccessFilter extends OncePerRequestFilter {
    public static final String CONTEXT = GitAccessFilter.class.getName();

    public record GitContext(RepoAccess access, TokenIdentity identity) {}

    private static final Pattern PATH = Pattern.compile(
            "^/git/([A-Za-z0-9-]{1,39})/([A-Za-z0-9._-]{1,104})/(info/refs|git-upload-pack|git-receive-pack)$");

    private final RepositoryClient repositories;
    private final AuthClient auth;

    public GitAccessFilter(RepositoryClient repositories, AuthClient auth) {
        this.repositories = repositories;
        this.auth = auth;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var match = PATH.matcher(req.getRequestURI().substring(req.getContextPath().length()));
        if (!match.matches()) {
            res.sendError(404);
            return;
        }
        String owner = match.group(1);
        String name = match.group(2).endsWith(".git") ? match.group(2).substring(0, match.group(2).length() - 4) : match.group(2);
        String service = "info/refs".equals(match.group(3)) ? req.getParameter("service") : match.group(3);
        if (name.equals(".") || name.equals("..") || name.isEmpty()) {
            res.sendError(404);
            return;
        }
        if (!"git-upload-pack".equals(service) && !"git-receive-pack".equals(service)) {
            res.sendError(403, "Only the Git smart HTTP protocol is supported");
            return;
        }
        boolean write = "git-receive-pack".equals(service);

        try {
            TokenIdentity identity = authenticate(req.getHeader("Authorization"));
            RepoAccess access;
            try {
                access = repositories.byName(owner, name, identity == null ? null : identity.userId());
            } catch (FeignException.NotFound e) {
                access = null;
            }
            // Anonymous users cannot tell a private repository from a missing one.
            if (identity == null && (write || access == null || !access.permission().atLeast(Permission.READ))) {
                challenge(res);
                return;
            }
            if (access == null || !access.permission().atLeast(Permission.READ)) {
                res.sendError(404, "Repository not found");
                return;
            }
            if (identity != null && (write || access.isPrivate())) {
                boolean canWrite = identity.scopes().contains("repo:write");
                boolean scoped = write ? canWrite : canWrite || identity.scopes().contains("repo:read");
                if (!scoped || (write && !access.permission().atLeast(Permission.WRITE))) {
                    res.sendError(403, "You do not have permission to " + (write ? "push to" : "read") + " this repository");
                    return;
                }
            }
            req.setAttribute(CONTEXT, new GitContext(access, identity));
        } catch (InvalidCredentials e) {
            challenge(res);
            return;
        } catch (FeignException e) {
            res.sendError(503, "TimeBlock is temporarily unable to verify access");
            return;
        }
        chain.doFilter(req, res);
    }

    private static class InvalidCredentials extends RuntimeException {}

    private TokenIdentity authenticate(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) return null;
        try {
            String[] pair = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8).split(":", 2);
            if (pair.length != 2 || !pair[1].startsWith("tbp_")) throw new InvalidCredentials();
            return auth.verifyToken(new AuthClient.TokenCheck(pair[0], pair[1]));
        } catch (IllegalArgumentException | FeignException.Unauthorized e) {
            throw new InvalidCredentials();
        }
    }

    private void challenge(HttpServletResponse res) throws IOException {
        res.setHeader("WWW-Authenticate", "Basic realm=\"TimeBlock\"");
        res.setStatus(401);
        res.setContentType("text/plain");
        res.getWriter().write("Use your TimeBlock username and a personal access token.\n");
    }
}
