package com.timeblock.git.service;

import static org.eclipse.jgit.lib.Constants.OBJ_BLOB;
import static org.eclipse.jgit.lib.Constants.R_HEADS;
import static org.eclipse.jgit.lib.Constants.R_TAGS;

import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.exception.ApiException;
import com.timeblock.git.dto.GitDtos;
import com.timeblock.git.mapper.CommitMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.dircache.DirCacheBuilder;
import org.eclipse.jgit.dircache.DirCacheEditor;
import org.eclipse.jgit.dircache.DirCacheEntry;
import org.eclipse.jgit.lib.*;
import org.eclipse.jgit.merge.MergeStrategy;
import org.eclipse.jgit.merge.ResolveMerger;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevTag;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.revwalk.RevWalkUtils;
import org.eclipse.jgit.revwalk.filter.RevFilter;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;
import org.eclipse.jgit.treewalk.EmptyTreeIterator;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.stereotype.Service;

/** Repository operations on bare repositories. Git objects are the only source of truth here. */
@Service
public class GitService {
    private static final int MAX_BLOB = 1_000_000;
    private static final int MAX_PATCH = 200_000;
    private static final int MAX_FILES = 300;
    private static final int MAX_COMMITS = 250;

    // ---------- references ----------

    /** Accepts only a branch, a tag or an object id, never arbitrary revision expressions. */
    public ObjectId resolve(Repository repo, String name) throws IOException {
        if (Repository.isValidRefName(R_HEADS + name)) {
            Ref ref = repo.exactRef(R_HEADS + name);
            if (ref == null) ref = repo.exactRef(R_TAGS + name);
            if (ref != null) {
                try (RevWalk walk = new RevWalk(repo)) {
                    return walk.parseCommit(ref.getObjectId()).copy();
                }
            }
        }
        if (name.matches("[0-9a-f]{7,40}")) {
            ObjectId id = repo.resolve(name);
            if (id != null) return id;
        }
        throw ApiException.notFound("Unknown branch, tag or commit: " + name);
    }

    public ObjectId branchTip(Repository repo, String branch) throws IOException {
        Ref ref = Repository.isValidRefName(R_HEADS + branch) ? repo.exactRef(R_HEADS + branch) : null;
        if (ref == null) throw ApiException.notFound("Branch not found: " + branch);
        return ref.getObjectId();
    }

    public void setHead(Repository repo, String branch) throws IOException {
        branchTip(repo, branch);
        repo.updateRef(Constants.HEAD).link(R_HEADS + branch);
    }

    // ---------- browsing ----------

    public GitDtos.Tree tree(Repository repo, String ref, String path) throws IOException {
        if (repo.getRefDatabase().getRefsByPrefix(R_HEADS).isEmpty()) {
            return new GitDtos.Tree(true, ref, List.of(), null);
        }
        try (RevWalk walk = new RevWalk(repo)) {
            RevCommit commit = walk.parseCommit(resolve(repo, ref));
            ObjectId treeId = commit.getTree();
            if (!path.isEmpty()) {
                try (TreeWalk found = TreeWalk.forPath(repo, path, commit.getTree())) {
                    if (found == null || !found.isSubtree()) throw ApiException.notFound("Directory not found");
                    treeId = found.getObjectId(0);
                }
            }
            var entries = new ArrayList<GitDtos.Entry>();
            try (TreeWalk tw = new TreeWalk(repo)) {
                tw.addTree(treeId);
                while (tw.next()) {
                    FileMode mode = tw.getFileMode(0);
                    String type = mode == FileMode.TREE ? "dir" : mode == FileMode.GITLINK ? "submodule" : "file";
                    long size = "file".equals(type) ? tw.getObjectReader().getObjectSize(tw.getObjectId(0), OBJ_BLOB) : 0;
                    entries.add(new GitDtos.Entry(tw.getNameString(),
                            path.isEmpty() ? tw.getNameString() : path + "/" + tw.getNameString(), type, size));
                }
            }
            entries.sort((a, b) -> a.type().equals(b.type()) ? a.name().compareToIgnoreCase(b.name())
                    : a.type().equals("dir") ? -1 : b.type().equals("dir") ? 1 : 0);
            return new GitDtos.Tree(false, ref, entries, CommitMapper.map(commit));
        }
    }

    public GitDtos.Blob blob(Repository repo, String ref, String path) throws IOException {
        try (RevWalk walk = new RevWalk(repo)) {
            RevCommit commit = walk.parseCommit(resolve(repo, ref));
            try (TreeWalk found = path.isEmpty() ? null : TreeWalk.forPath(repo, path, commit.getTree())) {
                if (found == null || found.isSubtree() || found.getFileMode(0) == FileMode.GITLINK) {
                    throw ApiException.notFound("File not found");
                }
                ObjectLoader loader = repo.open(found.getObjectId(0), OBJ_BLOB);
                if (loader.getSize() > MAX_BLOB) return new GitDtos.Blob(path, loader.getSize(), false, true, null);
                byte[] data = loader.getBytes();
                boolean binary = RawText.isBinary(data);
                return new GitDtos.Blob(path, data.length, binary, false,
                        binary ? null : new String(data, StandardCharsets.UTF_8));
            }
        }
    }

    public List<GitDtos.Commit> log(Repository repo, String ref, String path, int page, int size) throws IOException {
        if (repo.getRefDatabase().getRefsByPrefix(R_HEADS).isEmpty()) return List.of();
        try (Git git = new Git(repo)) {
            var command = git.log().add(resolve(repo, ref)).setSkip(Math.max(page, 0) * size).setMaxCount(size);
            if (!path.isEmpty()) command.addPath(path);
            var out = new ArrayList<GitDtos.Commit>();
            for (RevCommit c : command.call()) out.add(CommitMapper.map(c));
            return out;
        } catch (GitAPIException e) {
            throw new IOException(e);
        }
    }

    public GitDtos.CommitDetail commit(Repository repo, String sha) throws IOException {
        try (RevWalk walk = new RevWalk(repo)) {
            RevCommit commit = walk.parseCommit(resolve(repo, sha));
            RevTree parent = commit.getParentCount() == 0 ? null : walk.parseCommit(commit.getParent(0)).getTree();
            return new GitDtos.CommitDetail(CommitMapper.map(commit), diff(repo, parent, commit.getTree()));
        }
    }

    private List<GitDtos.FileDiff> diff(Repository repo, RevTree from, RevTree to) throws IOException {
        var result = new ArrayList<GitDtos.FileDiff>();
        var out = new ByteArrayOutputStream();
        try (ObjectReader reader = repo.newObjectReader(); DiffFormatter formatter = new DiffFormatter(out)) {
            formatter.setRepository(repo);
            formatter.setDetectRenames(true);
            var oldTree = from == null ? new EmptyTreeIterator() : new CanonicalTreeParser(null, reader, from);
            var newTree = new CanonicalTreeParser(null, reader, to);
            for (DiffEntry entry : formatter.scan(oldTree, newTree)) {
                if (result.size() >= MAX_FILES) break;
                int added = 0;
                int removed = 0;
                for (Edit edit : formatter.toFileHeader(entry).toEditList()) {
                    added += edit.getLengthB();
                    removed += edit.getLengthA();
                }
                out.reset();
                formatter.format(entry);
                formatter.flush();
                String patch = out.size() > MAX_PATCH ? null : out.toString(StandardCharsets.UTF_8);
                boolean deleted = entry.getChangeType() == DiffEntry.ChangeType.DELETE;
                result.add(new GitDtos.FileDiff(deleted ? entry.getOldPath() : entry.getNewPath(), entry.getOldPath(),
                        entry.getChangeType().name(), added, removed, patch));
            }
        }
        return result;
    }

    // ---------- branches and tags ----------

    public List<GitDtos.Branch> branches(Repository repo, List<BranchRule> rules, String defaultBranch) throws IOException {
        var out = new ArrayList<GitDtos.Branch>();
        Ref main = repo.exactRef(R_HEADS + defaultBranch);
        for (Ref ref : repo.getRefDatabase().getRefsByPrefix(R_HEADS)) {
            String name = ref.getName().substring(R_HEADS.length());
            int[] counts = main == null ? new int[] {0, 0} : aheadBehind(repo, main.getObjectId(), ref.getObjectId());
            out.add(new GitDtos.Branch(name, ref.getObjectId().name(), name.equals(defaultBranch),
                    rules.stream().anyMatch(r -> r.matches(name)), counts[0], counts[1]));
        }
        return out;
    }

    private int[] aheadBehind(Repository repo, ObjectId base, ObjectId head) throws IOException {
        try (RevWalk walk = new RevWalk(repo)) {
            int ahead = RevWalkUtils.count(walk, walk.parseCommit(head), walk.parseCommit(base));
            walk.reset();
            int behind = RevWalkUtils.count(walk, walk.parseCommit(base), walk.parseCommit(head));
            return new int[] {ahead, behind};
        }
    }

    public void createBranch(Repository repo, String name, String from) throws IOException {
        if (!Repository.isValidRefName(R_HEADS + name) || name.startsWith("-")) {
            throw ApiException.badRequest("Invalid branch name");
        }
        update(repo, R_HEADS + name, ObjectId.zeroId(), resolve(repo, from), "branch: created from " + from);
    }

    public void deleteBranch(Repository repo, String name, String defaultBranch, List<BranchRule> rules) throws IOException {
        if (name.equals(defaultBranch)) throw ApiException.forbidden("The default branch cannot be deleted");
        if (rules.stream().anyMatch(r -> r.matches(name))) throw ApiException.forbidden("This branch is protected");
        RefUpdate update = repo.updateRef(R_HEADS + name);
        update.setExpectedOldObjectId(branchTip(repo, name));
        update.setForceUpdate(true);
        RefUpdate.Result result = update.delete();
        if (result != RefUpdate.Result.FORCED) throw ApiException.conflict("Could not delete branch: " + result);
    }

    public List<GitDtos.Tag> tags(Repository repo) throws IOException {
        var out = new ArrayList<GitDtos.Tag>();
        try (RevWalk walk = new RevWalk(repo)) {
            for (Ref ref : repo.getRefDatabase().getRefsByPrefix(R_TAGS)) {
                var object = walk.parseAny(ref.getObjectId());
                String message = null;
                if (object instanceof RevTag tag) {
                    walk.parseBody(tag);
                    message = tag.getFullMessage().strip();
                }
                out.add(new GitDtos.Tag(ref.getName().substring(R_TAGS.length()), walk.peel(object).name(), message));
            }
        }
        return out;
    }

    public void createTag(Repository repo, GitDtos.CreateTag request, String user) throws IOException {
        if (!Repository.isValidRefName(R_TAGS + request.name()) || request.name().startsWith("-")) {
            throw ApiException.badRequest("Invalid tag name");
        }
        if (repo.exactRef(R_TAGS + request.name()) != null) throw ApiException.conflict("Tag already exists");
        try (Git git = new Git(repo); RevWalk walk = new RevWalk(repo)) {
            git.tag().setName(request.name()).setObjectId(walk.parseCommit(resolve(repo, request.ref())))
                    .setMessage(request.message() == null ? request.name() : request.message())
                    .setTagger(identity(user)).call();
        } catch (GitAPIException e) {
            throw new IOException(e);
        }
    }

    public void deleteTag(Repository repo, String name) throws IOException {
        if (repo.exactRef(R_TAGS + name) == null) throw ApiException.notFound("Tag not found");
        try (Git git = new Git(repo)) {
            git.tagDelete().setTags(R_TAGS + name).call();
        } catch (GitAPIException e) {
            throw new IOException(e);
        }
    }

    // ---------- comparison, merge, commits ----------

    private record TrialMerge(boolean clean, ObjectId tree, List<String> conflicts) {}

    private TrialMerge tryMerge(Repository repo, ObjectInserter inserter, ObjectId ours, ObjectId theirs) throws IOException {
        ResolveMerger merger = (ResolveMerger) MergeStrategy.RECURSIVE.newMerger(repo, true);
        merger.setObjectInserter(inserter);
        boolean clean = merger.merge(ours, theirs);
        var conflicts = new ArrayList<String>(merger.getUnmergedPaths());
        if (!clean && merger.getFailingPaths() != null) conflicts.addAll(merger.getFailingPaths().keySet());
        return new TrialMerge(clean, clean ? merger.getResultTreeId().copy() : null, conflicts.stream().distinct().toList());
    }

    public GitDtos.Comparison compare(Repository repo, String base, String head) throws IOException {
        ObjectId baseId = resolve(repo, base);
        ObjectId headId = resolve(repo, head);
        try (RevWalk walk = new RevWalk(repo)) {
            walk.setRevFilter(RevFilter.MERGE_BASE);
            walk.markStart(walk.parseCommit(baseId));
            walk.markStart(walk.parseCommit(headId));
            RevCommit mergeBase = walk.next();
            RevTree baseTree = null;
            String mergeBaseSha = null;
            if (mergeBase != null) {
                mergeBaseSha = mergeBase.name();
                walk.reset();
                walk.setRevFilter(RevFilter.ALL);
                walk.parseHeaders(mergeBase);
                baseTree = walk.parseCommit(ObjectId.fromString(mergeBaseSha)).getTree();
            }
            walk.reset();
            walk.setRevFilter(RevFilter.ALL);
            walk.markStart(walk.parseCommit(headId));
            walk.markUninteresting(walk.parseCommit(baseId));
            var commits = new ArrayList<GitDtos.Commit>();
            for (RevCommit c : walk) {
                if (commits.size() >= MAX_COMMITS) break;
                commits.add(CommitMapper.map(c));
            }
            walk.reset();
            RevTree headTree = walk.parseCommit(headId).getTree();
            int[] counts = aheadBehind(repo, baseId, headId);
            TrialMerge trial;
            try (ObjectInserter scratch = repo.newObjectInserter()) {
                trial = mergeBaseSha == null ? new TrialMerge(false, null, List.of()) : tryMerge(repo, scratch, baseId, headId);
            }
            return new GitDtos.Comparison(baseId.name(), headId.name(), mergeBaseSha, counts[0], counts[1],
                    trial.clean(), trial.conflicts(), commits, diff(repo, baseTree, headTree));
        }
    }

    /** Merges head into base. Fails instead of overwriting if either branch moved. */
    public String merge(Repository repo, GitDtos.Merge request) throws IOException {
        ObjectId ours = branchTip(repo, request.base());
        ObjectId theirs = branchTip(repo, request.head());
        if (request.expectedHead() != null && !theirs.name().equals(request.expectedHead())) {
            throw ApiException.conflict("The source branch changed; review the new commits and retry");
        }
        try (RevWalk walk = new RevWalk(repo); ObjectInserter inserter = repo.newObjectInserter()) {
            if (walk.isMergedInto(walk.parseCommit(theirs), walk.parseCommit(ours))) {
                throw ApiException.conflict("There is nothing to merge");
            }
            TrialMerge trial = tryMerge(repo, inserter, ours, theirs);
            if (!trial.clean()) throw ApiException.conflict("Merge conflicts in: " + String.join(", ", trial.conflicts()));
            boolean squash = "squash".equals(request.strategy());
            ObjectId commit = writeCommit(inserter, trial.tree(), squash ? List.of(ours) : List.of(ours, theirs),
                    request.authorName(), request.message());
            inserter.flush();
            update(repo, R_HEADS + request.base(), ours, commit, "merge " + request.head());
            return commit.name();
        }
    }

    /** Creates or replaces one file as a new commit (used for README editing and repository initialisation). */
    public String writeFile(Repository repo, String branch, String path, String content, String message, String author)
            throws IOException {
        if (path.startsWith("/") || path.endsWith("/") || path.contains("\\") || path.indexOf('\0') >= 0
                || java.util.Arrays.stream(path.split("/", -1))
                        .anyMatch(s -> s.isEmpty() || s.equals(".") || s.equals("..") || s.equalsIgnoreCase(".git"))) {
            throw ApiException.badRequest("Invalid file path");
        }
        Ref ref = repo.exactRef(R_HEADS + branch);
        boolean initial = repo.getRefDatabase().getRefsByPrefix(R_HEADS).isEmpty();
        if (ref == null && !initial) throw ApiException.notFound("Branch not found");
        ObjectId parent = ref == null ? ObjectId.zeroId() : ref.getObjectId();
        try (ObjectInserter inserter = repo.newObjectInserter(); ObjectReader reader = repo.newObjectReader();
             RevWalk walk = new RevWalk(reader)) {
            DirCache cache = DirCache.newInCore();
            if (ref != null) {
                RevTree tree = walk.parseCommit(parent).getTree();
                rejectTypeConflict(repo, tree, path);
                DirCacheBuilder builder = cache.builder();
                builder.addTree(new byte[0], DirCacheEntry.STAGE_0, reader, tree);
                builder.finish();
            }
            ObjectId blob = inserter.insert(OBJ_BLOB, content.getBytes(StandardCharsets.UTF_8));
            DirCacheEditor editor = cache.editor();
            editor.add(new DirCacheEditor.PathEdit(path) {
                @Override
                public void apply(DirCacheEntry entry) {
                    if (entry.getRawMode() == 0) entry.setFileMode(FileMode.REGULAR_FILE);
                    entry.setObjectId(blob);
                }
            });
            editor.finish();
            ObjectId tree = cache.writeTree(inserter);
            ObjectId commit = writeCommit(inserter, tree, ref == null ? List.of() : List.of(parent), author, message);
            inserter.flush();
            update(repo, R_HEADS + branch, parent, commit, "commit: " + message);
            return commit.name();
        }
    }

    private void rejectTypeConflict(Repository repo, RevTree tree, String path) throws IOException {
        for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1)) {
            try (TreeWalk found = TreeWalk.forPath(repo, path.substring(0, slash), tree)) {
                if (found != null && !found.isSubtree()) throw ApiException.conflict("A file exists where a directory is needed");
            }
        }
        try (TreeWalk found = TreeWalk.forPath(repo, path, tree)) {
            if (found != null && found.isSubtree()) throw ApiException.conflict("A directory exists at that path");
        }
    }

    private static PersonIdent identity(String user) { return new PersonIdent(user, user + "@users.timeblock.local"); }

    private ObjectId writeCommit(ObjectInserter inserter, ObjectId tree, List<ObjectId> parents, String author, String message)
            throws IOException {
        CommitBuilder builder = new CommitBuilder();
        builder.setTreeId(tree);
        builder.setParentIds(parents);
        builder.setAuthor(identity(author));
        builder.setCommitter(identity(author));
        builder.setMessage(message.endsWith("\n") ? message : message + "\n");
        return inserter.insert(builder);
    }

    /** Compare-and-swap reference update: concurrent writers cannot silently overwrite each other. */
    private void update(Repository repo, String name, ObjectId expected, ObjectId next, String log) throws IOException {
        RefUpdate update = repo.updateRef(name);
        update.setExpectedOldObjectId(expected);
        update.setNewObjectId(next);
        update.setRefLogMessage(log, false);
        RefUpdate.Result result = update.update();
        if (result != RefUpdate.Result.NEW && result != RefUpdate.Result.FAST_FORWARD) {
            throw ApiException.conflict("The branch changed or already exists (" + result + ")");
        }
    }
}
