package com.timeblock.git.config;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.git.event.GitEvents;
import com.timeblock.git.security.GitAccessFilter;
import com.timeblock.git.security.GitAccessFilter.GitContext;
import com.timeblock.git.service.RepositoryStorage;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.eclipse.jgit.errors.RepositoryNotFoundException;
import org.eclipse.jgit.http.server.GitServlet;
import org.eclipse.jgit.http.server.resolver.AsIsFileService;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.ReceiveCommand;
import org.eclipse.jgit.transport.ReceivePack;
import org.eclipse.jgit.transport.UploadPack;
import org.eclipse.jgit.transport.resolver.ServiceNotAuthorizedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

@Configuration
public class GitHttpConfig {

    @Bean
    FilterRegistrationBean<GitAccessFilter> gitAccessFilter(RepositoryClient repositories, AuthClient auth) {
        var registration = new FilterRegistrationBean<>(new GitAccessFilter(repositories, auth));
        registration.addUrlPatterns("/git/*");
        return registration;
    }

    @Bean
    ServletRegistrationBean<GitServlet> gitServlet(RepositoryStorage storage, GitEvents events,
            @Value("${timeblock.git.max-pack-size}") DataSize maxPack,
            @Value("${timeblock.git.max-object-size}") DataSize maxObject) {
        GitServlet servlet = new GitServlet();
        servlet.setAsIsFileService(AsIsFileService.DISABLED);
        servlet.setRepositoryResolver((HttpServletRequest req, String name) -> {
            GitContext context = (GitContext) req.getAttribute(GitAccessFilter.CONTEXT);
            if (context == null) throw new RepositoryNotFoundException(name);
            try {
                return storage.open(context.access().storageKey());
            } catch (java.io.IOException e) {
                throw new RepositoryNotFoundException(name, e);
            }
        });
        servlet.setUploadPackFactory((req, repo) -> {
            UploadPack pack = new UploadPack(repo);
            pack.setTimeout(300);
            return pack;
        });
        servlet.setReceivePackFactory((req, repo) -> receivePack(req, repo, events, maxPack.toBytes(), maxObject.toBytes()));
        var registration = new ServletRegistrationBean<>(servlet, "/git/*");
        registration.setName("git");
        return registration;
    }

    private ReceivePack receivePack(HttpServletRequest req, Repository repo, GitEvents events, long maxPack, long maxObject)
            throws ServiceNotAuthorizedException {
        GitContext context = (GitContext) req.getAttribute(GitAccessFilter.CONTEXT);
        if (context == null || context.identity() == null) throw new ServiceNotAuthorizedException();
        RepoAccess access = context.access();
        String user = context.identity().username();
        UUID userId = context.identity().userId();

        ReceivePack pack = new ReceivePack(repo);
        pack.setRefLogIdent(new PersonIdent(user, user + "@users.timeblock.local"));
        pack.setCheckReceivedObjects(true);
        pack.setAllowCreates(true);
        pack.setAllowDeletes(true);
        pack.setAllowNonFastForwards(true); // restricted per branch below
        pack.setMaxPackSizeLimit(maxPack);
        pack.setMaxObjectSizeLimit(maxObject);
        pack.setTimeout(300);
        pack.setPreReceiveHook((rp, commands) -> {
            for (ReceiveCommand command : commands) {
                String rejection = rejection(access, command);
                if (rejection != null) {
                    command.setResult(ReceiveCommand.Result.REJECTED_OTHER_REASON, rejection);
                    rp.sendMessage("TimeBlock rejected " + command.getRefName() + ": " + rejection);
                }
            }
        });
        pack.setPostReceiveHook((rp, commands) -> {
            var event = new GitEvents.Context(access.id(), access.fullName(), access.isPrivate(), userId, user);
            for (ReceiveCommand command : commands) {
                if (command.getResult() == ReceiveCommand.Result.OK) {
                    events.branchUpdated(rp.getRepository(), event, command.getRefName(), command.getOldId(), command.getNewId());
                }
            }
        });
        return pack;
    }

    static String rejection(RepoAccess access, ReceiveCommand command) {
        String ref = command.getRefName();
        if (ref.startsWith(Constants.R_TAGS)) return null;
        if (!ref.startsWith(Constants.R_HEADS)) return "only branches and tags may be pushed";
        String branch = ref.substring(Constants.R_HEADS.length());
        boolean delete = command.getType() == ReceiveCommand.Type.DELETE;
        if (delete && branch.equals(access.defaultBranch())) return "the default branch cannot be deleted";
        for (BranchRule rule : access.rules()) {
            if (!rule.matches(branch)) continue;
            if (delete) return "protected branch cannot be deleted";
            if (command.getType() == ReceiveCommand.Type.UPDATE_NONFASTFORWARD && !rule.allowForcePush()) {
                return "force push to a protected branch";
            }
            if (rule.requirePullRequest() && command.getType() != ReceiveCommand.Type.CREATE) {
                return "protected branch requires a pull request";
            }
        }
        return null;
    }
}
