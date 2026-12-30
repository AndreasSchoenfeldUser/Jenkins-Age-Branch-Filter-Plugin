package io.jenkins.plugins.bitbucketserveragedrefs;

import com.atlassian.bitbucket.jenkins.internal.client.BitbucketClientFactory;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMRepository;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMSource;
import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMSourceContext;
import com.atlassian.bitbucket.jenkins.internal.scm.trait.BitbucketBranchDiscoveryTrait;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.ExtensionList;
import hudson.Util;
import hudson.util.FormValidation;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import jenkins.scm.api.SCMSource;
import jenkins.scm.api.trait.SCMSourceContext;
import jenkins.scm.api.trait.SCMSourceTrait;
import jenkins.scm.api.trait.SCMSourceTraitDescriptor;
import org.jenkinsci.Symbol;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.QueryParameter;
import org.kohsuke.stapler.verb.POST;

/** Behaviour „Filter by ref age“ für die Branch Source „Bitbucket server“ des Atlassian-Plugins. */
public class BitbucketServerAgedRefsTrait extends SCMSourceTrait {

    private final int retentionDays;
    private boolean filterBranches = true;
    private boolean filterPullRequests;
    private boolean filterTags;
    private String alwaysKeep = DescriptorImpl.DEFAULT_ALWAYS_KEEP;

    @DataBoundConstructor
    public BitbucketServerAgedRefsTrait(int retentionDays) {
        this.retentionDays = retentionDays;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public boolean isFilterBranches() {
        return filterBranches;
    }

    @DataBoundSetter
    public void setFilterBranches(boolean filterBranches) {
        this.filterBranches = filterBranches;
    }

    public boolean isFilterPullRequests() {
        return filterPullRequests;
    }

    @DataBoundSetter
    public void setFilterPullRequests(boolean filterPullRequests) {
        this.filterPullRequests = filterPullRequests;
    }

    public boolean isFilterTags() {
        return filterTags;
    }

    @DataBoundSetter
    public void setFilterTags(boolean filterTags) {
        this.filterTags = filterTags;
    }

    public String getAlwaysKeep() {
        return alwaysKeep;
    }

    @DataBoundSetter
    public void setAlwaysKeep(String alwaysKeep) {
        this.alwaysKeep = Util.fixNull(alwaysKeep).trim();
    }

    @Override
    protected void decorateContext(SCMSourceContext<?, ?> context) {
        if (!(context instanceof BitbucketSCMSourceContext)) {
            return;
        }
        BitbucketSCMSourceContext bitbucketContext = (BitbucketSCMSourceContext) context;
        if (retentionDays < 1) {
            bitbucketContext
                    .getTaskListener()
                    .getLogger()
                    .printf("Age filter: invalid maximum age of %d days, filter is not applied%n", retentionDays);
            return;
        }

        // Verwendet Server-Konfiguration und Credentials der Branch Source.
        Optional<BitbucketClientFactory> clientFactory = ExtensionList.lookupSingleton(
                        BitbucketBranchDiscoveryTrait.DescriptorImpl.class)
                .getClientFactory(bitbucketContext);
        if (clientFactory.isEmpty()) {
            bitbucketContext
                    .getTaskListener()
                    .getLogger()
                    .println("Age filter: Bitbucket server configuration missing, filter is not applied");
            return;
        }

        BitbucketSCMRepository repository = bitbucketContext.getRepository();
        CommitDateResolver resolver = new BitbucketCommitDateResolver(clientFactory
                .get()
                .getProjectClient(repository.getProjectKey())
                .getRepositoryClient(repository.getRepositorySlug())
                .getCommitClient());

        context.withFilter(new AgedRefsSCMHeadFilter(
                System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays),
                filterBranches,
                filterPullRequests,
                filterTags,
                alwaysKeep,
                resolver,
                bitbucketContext.getTaskListener()));
    }

    @Extension
    @Symbol("bitbucketServerAgedRefs")
    public static class DescriptorImpl extends SCMSourceTraitDescriptor {

        static final String DEFAULT_ALWAYS_KEEP = "main master develop release/*";

        /** Vorbelegung im Formular. */
        @Restricted(NoExternalUse.class)
        public String getDefaultAlwaysKeep() {
            return DEFAULT_ALWAYS_KEEP;
        }

        @NonNull
        @Override
        public String getDisplayName() {
            return "Filter by ref age (Bitbucket Server)";
        }

        @Override
        public Class<? extends SCMSourceContext> getContextClass() {
            return BitbucketSCMSourceContext.class;
        }

        @Override
        public Class<? extends SCMSource> getSourceClass() {
            return BitbucketSCMSource.class;
        }

        @POST
        @Restricted(NoExternalUse.class)
        public FormValidation doCheckRetentionDays(@QueryParameter String value) {
            return FormValidation.validatePositiveInteger(value);
        }
    }
}
