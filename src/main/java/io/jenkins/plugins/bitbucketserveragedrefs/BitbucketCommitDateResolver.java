package io.jenkins.plugins.bitbucketserveragedrefs;

import com.atlassian.bitbucket.jenkins.internal.client.BitbucketCommitClient;
import com.atlassian.bitbucket.jenkins.internal.model.BitbucketCommit;
import edu.umd.cs.findbugs.annotations.NonNull;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Fragt das Commit-Datum über die REST API von Bitbucket ab.
 *
 * <p>Das Datum eines Commits ist unveränderlich. Der Cache gilt deshalb über mehrere Scans hinweg, sodass
 * nach dem ersten Scan nur noch neue Commits abgefragt werden.
 */
class BitbucketCommitDateResolver implements CommitDateResolver {

    private static final int MAX_CACHE_ENTRIES = 20_000;

    private static final Map<String, Long> CACHE =
            Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                    return size() > MAX_CACHE_ENTRIES;
                }
            });

    private final BitbucketCommitClient client;

    BitbucketCommitDateResolver(@NonNull BitbucketCommitClient client) {
        this.client = client;
    }

    @NonNull
    @Override
    public OptionalLong resolve(@NonNull String commitHash) {
        Long cached = CACHE.get(commitHash);
        if (cached != null) {
            return OptionalLong.of(cached);
        }
        BitbucketCommit commit = client.getCommit(commitHash);
        if (commit == null || commit.getCommitterTimestamp() <= 0) {
            return OptionalLong.empty();
        }
        CACHE.put(commitHash, commit.getCommitterTimestamp());
        return OptionalLong.of(commit.getCommitterTimestamp());
    }

    /** Nur für Tests. */
    static void clearCache() {
        CACHE.clear();
    }
}
