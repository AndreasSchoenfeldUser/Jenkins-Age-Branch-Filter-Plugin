package io.jenkins.plugins.bitbucketserveragedrefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.atlassian.bitbucket.jenkins.internal.client.BitbucketCommitClient;
import com.atlassian.bitbucket.jenkins.internal.client.exception.BitbucketClientException;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketCommit;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketDefaultBranch;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketProject;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketPullRequest;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketPullRequestRef;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketPullRequestState;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketRefType;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketRepository;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketTag;
import com.atlassian.bitbucket.jenkins.internal.model.RepositoryState;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketBranchSCMHead;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketPullRequestSCMHead;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketTagSCMHead;
import hudson.model.TaskListener;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicInteger;
import jenkins.scm.api.SCMHead;
import org.junit.Before;
import org.junit.Test;

public class AgedRefsSCMHeadFilterTest {

    private static final long CUTOFF = 1_000_000L;
    private static final CommitDateResolver OLD = hash -> OptionalLong.of(CUTOFF - 1);
    private static final CommitDateResolver NEW = hash -> OptionalLong.of(CUTOFF);

    @Before
    public void clearCache() {
        BitbucketCommitDateResolver.clearCache();
    }

    @Test
    public void excludesOnlyRefsBeforeCutoff() {
        assertTrue(filter(null, OLD).isExcluded(null, branch("feature/a")));
        assertFalse(filter(null, NEW).isExcluded(null, branch("feature/a")));
    }

    @Test
    public void filtersEachRefTypeSeparately() {
        SCMHead[] heads = {branch("b"), pullRequest(), tag()};
        for (int selected = 0; selected < heads.length; selected++) {
            AgedRefsSCMHeadFilter filter = new AgedRefsSCMHeadFilter(
                    CUTOFF, selected == 0, selected == 1, selected == 2, null, OLD, TaskListener.NULL);
            for (int i = 0; i < heads.length; i++) {
                assertEquals(heads[i].getName(), i == selected, filter.isExcluded(null, heads[i]));
            }
        }
    }

    @Test
    public void neverExcludesProtectedNames() {
        AgedRefsSCMHeadFilter filter = filter(" main  release/* ", OLD);
        assertFalse(filter.isExcluded(null, branch("main")));
        assertFalse(filter.isExcluded(null, branch("release/1.0")));
        assertTrue(filter.isExcluded(null, branch("maintenance")));
        assertTrue(filter.isExcluded(null, branch("my/release/1.0")));
    }

    @Test
    public void treatsRegexCharactersLiterally() {
        assertTrue(AgedRefsSCMHeadFilter.toPattern("v1.0*").matcher("v1.0-rc").matches());
        assertFalse(AgedRefsSCMHeadFilter.toPattern("v1.0").matcher("v1x0").matches());
    }

    @Test
    public void keepsRefWhenAgeIsUnknown() {
        assertFalse(filter(null, hash -> OptionalLong.empty()).isExcluded(null, branch("feature/a")));
        assertFalse(filter(null, hash -> {
                    throw new BitbucketClientException("down");
                })
                .isExcluded(null, branch("feature/a")));
    }

    @Test
    public void keepsRefWithoutCommit() {
        CommitDateResolver mustNotBeCalled = hash -> {
            throw new AssertionError("unexpected lookup");
        };
        assertFalse(filter(null, mustNotBeCalled).isExcluded(null, new BitbucketBranchSCMHead("feature/a")));
        assertFalse(filter(null, mustNotBeCalled).isExcluded(null, branch("feature/a", "0".repeat(40))));
    }

    @Test
    public void queriesEachCommitOnlyOnce() {
        AtomicInteger calls = new AtomicInteger();
        BitbucketCommitClient client = id -> {
            calls.incrementAndGet();
            return new BitbucketCommit(id, id, 42L, "message");
        };
        assertEquals(42L, new BitbucketCommitDateResolver(client).resolve("abc").getAsLong());
        assertEquals(42L, new BitbucketCommitDateResolver(client).resolve("abc").getAsLong());
        assertEquals(1, calls.get());
    }

    @Test
    public void doesNotCacheMissingCommits() {
        assertTrue(new BitbucketCommitDateResolver(id -> null).resolve("abc").isEmpty());
        BitbucketCommitClient client = id -> new BitbucketCommit(id, id, 42L, "message");
        assertTrue(new BitbucketCommitDateResolver(client).resolve("abc").isPresent());
    }

    private static AgedRefsSCMHeadFilter filter(String alwaysKeep, CommitDateResolver resolver) {
        return new AgedRefsSCMHeadFilter(CUTOFF, true, true, true, alwaysKeep, resolver, TaskListener.NULL);
    }

    private static BitbucketBranchSCMHead branch(String name) {
        return branch(name, "a1b2c3");
    }

    private static BitbucketBranchSCMHead branch(String name, String commit) {
        return new BitbucketBranchSCMHead(new BitbucketDefaultBranch(
                "refs/heads/" + name, name, BitbucketRefType.BRANCH, commit, commit, false));
    }

    private static BitbucketTagSCMHead tag() {
        return new BitbucketTagSCMHead(new BitbucketTag("refs/tags/v1", "v1", "a1b2c3"));
    }

    private static BitbucketPullRequestSCMHead pullRequest() {
        BitbucketRepository repository = new BitbucketRepository(
                1, "repo", null, new BitbucketProject("PROJ", null, "Project"), "repo", RepositoryState.AVAILABLE);
        return new BitbucketPullRequestSCMHead(new BitbucketPullRequest(
                123,
                BitbucketPullRequestState.OPEN,
                new BitbucketPullRequestRef("refs/heads/feature/a", "feature/a", repository, "a1b2c3"),
                new BitbucketPullRequestRef("refs/heads/main", "main", repository, "d4e5f6"),
                CUTOFF,
                "title",
                null));
    }
}
