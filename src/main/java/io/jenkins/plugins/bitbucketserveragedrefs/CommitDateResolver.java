package io.jenkins.plugins.bitbucketserveragedrefs;

import edu.umd.cs.findbugs.annotations.NonNull;
import java.util.OptionalLong;

/** Liefert das Committer-Datum zu einem Commit-Hash. */
@FunctionalInterface
interface CommitDateResolver {

    /**
     * @return Zeitstempel in Millisekunden oder leer, wenn der Commit nicht gefunden wurde
     */
    @NonNull
    OptionalLong resolve(@NonNull String commitHash);
}
