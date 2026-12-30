package io.jenkins.plugins.bitbucketserveragedrefs;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.atlassian.bitbucket.jenkins.internal.config.BitbucketPluginConfiguration;
import com.atlassian.bitbucket.jenkins.internal.config.BitbucketServerConfiguration;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMSource;
import com.atlassian.bitbucket.jenkins.internal.scm.trait.BitbucketBranchDiscoveryTrait;
import com.atlassian.bitbucket.jenkins.internal.scm.trait.BitbucketPullRequestDiscoveryTrait;
import com.atlassian.bitbucket.jenkins.internal.scm.trait.BitbucketTagDiscoveryTrait;
import com.cloudbees.hudson.plugins.folder.computed.DefaultOrphanedItemStrategy;
import hudson.ExtensionList;
import hudson.model.Result;
import java.nio.file.Files;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import jenkins.branch.BranchProperty;
import jenkins.branch.BranchSource;
import jenkins.branch.DefaultBranchPropertyStrategy;
import jenkins.branch.NoTriggerBranchProperty;
import org.jenkinsci.plugins.workflow.multibranch.WorkflowMultiBranchProject;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.jvnet.hudson.test.JenkinsRule;

/** Führt vollständige Scans eines Multibranch-Jobs gegen einen simulierten Bitbucket Server aus. */
public class AgedRefsScanTest {

    private static final Instant NEW = Instant.now().minus(1, ChronoUnit.DAYS);
    private static final Instant OLD = Instant.now().minus(100, ChronoUnit.DAYS);

    @Rule
    public JenkinsRule j = new JenkinsRule();

    @Rule
    public BitbucketServerStub bitbucket = new BitbucketServerStub();

    private int commits;

    @Before
    public void setUp() {
        BitbucketCommitDateResolver.clearCache();
        ExtensionList.lookupSingleton(BitbucketPluginConfiguration.class)
                .setServerList(List.of(new BitbucketServerConfiguration("none", bitbucket.getUrl(), "server")));
    }

    @Test
    public void createsJobsOnlyForExpectedRefs() throws Exception {
        String newBranch = commit(NEW);
        String oldBranch = commit(OLD);
        String protectedBranch = commit(OLD);
        String missing = failingCommit(404);
        String broken = failingCommit(500);
        String newPullRequest = commit(NEW);
        String oldPullRequest = commit(OLD);
        String newTag = commit(NEW);
        String oldTag = commit(OLD);
        bitbucket.addBranch("feature/new", newBranch);
        bitbucket.addBranch("feature/old", oldBranch);
        bitbucket.addBranch("main", protectedBranch);
        bitbucket.addBranch("feature/http-404", missing);
        bitbucket.addBranch("feature/http-500", broken);
        bitbucket.addPullRequest(1, newPullRequest);
        bitbucket.addPullRequest(2, oldPullRequest);
        bitbucket.addTag("v2", newTag);
        bitbucket.addTag("v1", oldTag);
        String[] expectedJobs = {"feature/new", "main", "feature/http-404", "feature/http-500", "PR-1", "v2"};

        WorkflowMultiBranchProject project = createProject(30);
        String log = scan(project);

        assertThat(jobs(project), containsInAnyOrder(expectedJobs));
        for (String excluded : List.of("feature/old", "PR-2", "v1")) {
            assertThat(
                    log,
                    containsString("Age filter: excluding " + excluded + ", last commit "
                            + Instant.ofEpochMilli(OLD.toEpochMilli())));
        }
        assertThat(log, containsString("Age filter: keeping feature/http-404, commit date lookup failed"));
        assertThat(log, containsString("Age filter: keeping feature/http-500, commit date lookup failed"));
        // Der geschützte Branch wird ohne Abfrage behalten.
        assertThat(
                bitbucket.takeCommitQueries(),
                containsInAnyOrder(
                        newBranch, oldBranch, missing, broken, newPullRequest, oldPullRequest, newTag, oldTag));

        scan(project);

        assertThat(jobs(project), containsInAnyOrder(expectedJobs));
        // Bekannte Commits kommen aus dem Cache, nur die Fehlschläge werden wiederholt.
        assertThat(bitbucket.takeCommitQueries(), containsInAnyOrder(missing, broken));
    }

    @Test
    public void reportsInvalidRetentionDays() throws Exception {
        bitbucket.addBranch("feature/old", commit(OLD));

        WorkflowMultiBranchProject project = createProject(0);
        String log = scan(project);

        assertThat(jobs(project), containsInAnyOrder("feature/old"));
        assertThat(bitbucket.takeCommitQueries(), empty());
        assertThat(log, containsString("Age filter: invalid maximum age of 0 days, filter is not applied"));
        assertThat(log, not(containsString("Age filter: excluding")));
    }

    @Test
    public void disablesJobOfAgedBranchWhenOrphansAreKept() throws Exception {
        WorkflowMultiBranchProject project = createProjectWithAgingBranch();
        project.setOrphanedItemStrategy(new DefaultOrphanedItemStrategy(false, "", ""));

        String log = scan(project);

        assertThat(log, containsString("Age filter: excluding feature/aging"));
        assertThat(jobs(project), containsInAnyOrder("feature/new", "feature/aging"));
        assertTrue(project.getItemByBranchName("feature/aging").isDisabled());
        assertFalse(project.getItemByBranchName("feature/new").isDisabled());
    }

    @Test
    public void removesJobOfAgedBranchByDefault() throws Exception {
        WorkflowMultiBranchProject project = createProjectWithAgingBranch();

        String log = scan(project);

        assertThat(log, containsString("Age filter: excluding feature/aging"));
        assertThat(jobs(project), containsInAnyOrder("feature/new"));
    }

    /**
     * Liefert ein Projekt mit zwei Jobs, von denen {@code feature/aging} beim nächsten Scan zu alt ist. Statt zu
     * warten, verkürzt der Test die Frist. Der Stichtag rückt damit wie im Betrieb über das Commit-Datum im Cache.
     */
    private WorkflowMultiBranchProject createProjectWithAgingBranch() throws Exception {
        bitbucket.addBranch("feature/new", commit(NEW));
        bitbucket.addBranch("feature/aging", commit(Instant.now().minus(20, ChronoUnit.DAYS)));
        WorkflowMultiBranchProject project = createProject(30);
        scan(project);
        assertThat(jobs(project), containsInAnyOrder("feature/new", "feature/aging"));
        assertFalse(project.getItemByBranchName("feature/aging").isDisabled());

        project.setSourcesList(List.of(createBranchSource(10)));
        return project;
    }

    private String commit(Instant date) {
        String hash = nextHash();
        bitbucket.setCommitDate(hash, date.toEpochMilli());
        return hash;
    }

    private String failingCommit(int status) {
        String hash = nextHash();
        bitbucket.failCommit(hash, status);
        return hash;
    }

    private String nextHash() {
        return String.format("%040x", ++commits);
    }

    private WorkflowMultiBranchProject createProject(int retentionDays) throws Exception {
        WorkflowMultiBranchProject project = j.createProject(WorkflowMultiBranchProject.class);
        project.getSourcesList().add(createBranchSource(retentionDays));
        return project;
    }

    private static BranchSource createBranchSource(int retentionDays) {
        BitbucketServerAgedRefsTrait trait = new BitbucketServerAgedRefsTrait(retentionDays);
        trait.setFilterPullRequests(true);
        trait.setFilterTags(true);
        BitbucketSCMSource source = new BitbucketSCMSource(
                "source",
                null,
                null,
                List.of(
                        new BitbucketBranchDiscoveryTrait(),
                        new BitbucketPullRequestDiscoveryTrait(),
                        new BitbucketTagDiscoveryTrait(),
                        trait),
                BitbucketServerStub.PROJECT,
                BitbucketServerStub.REPOSITORY,
                "server",
                null);
        // Der Scan soll keinen Webhook registrieren und die gefundenen Jobs nicht bauen.
        source.setWebhookRegistered(true);
        BranchSource branchSource = new BranchSource(source);
        branchSource.setStrategy(
                new DefaultBranchPropertyStrategy(new BranchProperty[] {new NoTriggerBranchProperty()}));
        return branchSource;
    }

    /** Führt einen Scan aus und liefert dessen Log. */
    private String scan(WorkflowMultiBranchProject project) throws Exception {
        project.scheduleBuild2(0).getFuture().get();
        j.waitUntilNoActivity();
        String log = Files.readString(project.getComputation().getLogFile().toPath());
        assertEquals(log, Result.SUCCESS, project.getComputation().getResult());
        return log;
    }

    private static List<String> jobs(WorkflowMultiBranchProject project) {
        return project.getItems().stream()
                .map(job -> project.getProjectFactory().getBranch(job).getHead().getName())
                .collect(Collectors.toList());
    }
}
