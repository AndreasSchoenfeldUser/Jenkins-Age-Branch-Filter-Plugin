package io.jenkins.plugins.bitbucketserveragedrefs;

import com.atlassian.bitbucket.jenkins.internal.client.exception.BitbucketClientException;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketBranchSCMHead;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketPullRequestSCMHead;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMHead;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketTagSCMHead;
import edu.umd.cs.findbugs.annotations.CheckForNull;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.model.TaskListener;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jenkins.scm.api.SCMHead;
import jenkins.scm.api.trait.SCMHeadFilter;
import jenkins.scm.api.trait.SCMSourceRequest;

/**
 * Schließt Referenzen aus, deren letzter Commit vor dem Stichtag liegt.
 *
 * <p>Lässt sich das Alter nicht ermitteln, bleibt die Referenz erhalten. Andernfalls könnte eine Störung in
 * Bitbucket dazu führen, dass Jenkins Jobs samt Build-Historie entfernt.
 */
class AgedRefsSCMHeadFilter extends SCMHeadFilter {

    private static final Pattern NULL_HASH = Pattern.compile("0+");

    private final long cutoffMillis;
    private final boolean filterBranches;
    private final boolean filterPullRequests;
    private final boolean filterTags;

    @CheckForNull
    private final Pattern keep;

    private final CommitDateResolver resolver;
    private final TaskListener listener;

    AgedRefsSCMHeadFilter(
            long cutoffMillis,
            boolean filterBranches,
            boolean filterPullRequests,
            boolean filterTags,
            @CheckForNull String alwaysKeep,
            @NonNull CommitDateResolver resolver,
            @NonNull TaskListener listener) {
        this.cutoffMillis = cutoffMillis;
        this.filterBranches = filterBranches;
        this.filterPullRequests = filterPullRequests;
        this.filterTags = filterTags;
        this.keep = toPattern(alwaysKeep);
        this.resolver = resolver;
        this.listener = listener;
    }

    @Override
    public boolean isExcluded(@CheckForNull SCMSourceRequest request, @NonNull SCMHead head) {
        if (!(head instanceof BitbucketSCMHead bitbucketHead) || !isFiltered(bitbucketHead)) {
            return false;
        }
        if (keep != null && keep.matcher(head.getName()).matches()) {
            return false;
        }

        String commit = bitbucketHead.getLatestCommit();
        // Beim Löschen einer Referenz meldet der Webhook einen Hash aus Nullen.
        if (commit == null || NULL_HASH.matcher(commit).matches()) {
            return false;
        }

        OptionalLong commitDate;
        try {
            commitDate = resolver.resolve(commit);
        } catch (BitbucketClientException e) {
            listener.getLogger()
                    .printf("Age filter: keeping %s, commit date lookup failed: %s%n", head.getName(), e.getMessage());
            return false;
        }
        if (commitDate.isEmpty()) {
            listener.getLogger().printf("Age filter: keeping %s, commit %s not found%n", head.getName(), commit);
            return false;
        }
        if (commitDate.getAsLong() >= cutoffMillis) {
            return false;
        }
        listener.getLogger()
                .printf(
                        "Age filter: excluding %s, last commit %s%n",
                        head.getName(), Instant.ofEpochMilli(commitDate.getAsLong()));
        return true;
    }

    private boolean isFiltered(BitbucketSCMHead head) {
        return (filterBranches && head instanceof BitbucketBranchSCMHead)
                || (filterPullRequests && head instanceof BitbucketPullRequestSCMHead)
                || (filterTags && head instanceof BitbucketTagSCMHead);
    }

    /** Wandelt durch Leerzeichen getrennte Wildcards in einen regulären Ausdruck um. */
    @CheckForNull
    static Pattern toPattern(@CheckForNull String wildcards) {
        if (wildcards == null || wildcards.isBlank()) {
            return null;
        }
        return Pattern.compile(Stream.of(wildcards.trim().split("\\s+"))
                .map(w -> Stream.of(w.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*")))
                .collect(Collectors.joining("|")));
    }
}
