package io.jenkins.plugins.bitbucketserveragedrefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.atlassian.bitbucket.jenkins.internal.scm.BitbucketSCMSource;
import hudson.PluginWrapper;
import hudson.model.Items;
import java.util.List;
import jenkins.branch.BranchSource;
import jenkins.scm.api.trait.SCMSourceTrait;
import org.htmlunit.html.HtmlElementUtil;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlPage;
import org.jenkinsci.plugins.workflow.multibranch.WorkflowMultiBranchProject;
import org.junit.Rule;
import org.junit.Test;
import org.jvnet.hudson.test.JenkinsRule;

/** Prüft Registrierung und Formular in einer laufenden Jenkins-Instanz. */
public class BitbucketServerAgedRefsTraitTest {

    @Rule
    public JenkinsRule j = new JenkinsRule();

    @Test
    public void isOfferedByBitbucketServerSource() {
        BitbucketSCMSource.DescriptorImpl source =
                j.jenkins.getDescriptorByType(BitbucketSCMSource.DescriptorImpl.class);
        assertTrue(source.getTraitsDescriptorLists().stream()
                .anyMatch(list -> list.stream()
                        .anyMatch(d -> d instanceof BitbucketServerAgedRefsTrait.DescriptorImpl)));
    }

    /** Name und Link stammen aus der {@code pom.xml} und stehen in Jenkins unter „Installed plugins“. */
    @Test
    public void pluginManagerShowsNameAndRepository() {
        PluginWrapper plugin = j.jenkins.getPluginManager().getPlugin("bitbucket-server-scm-filter-aged-refs");
        assertEquals("Age Branch Filter", plugin.getDisplayName());
        assertEquals(
                "https://github.com/AndreasSchoenfeldUser/Jenkins-Age-Branch-Filter-Plugin", plugin.getUrl());
    }

    @Test
    public void formKeepsAllFields() throws Exception {
        // Alle Werte weichen vom Standard ab, damit ein nicht übertragenes Feld auffällt.
        BitbucketServerAgedRefsTrait trait = new BitbucketServerAgedRefsTrait(45);
        trait.setFilterBranches(false);
        trait.setFilterPullRequests(true);
        trait.setFilterTags(true);
        trait.setAlwaysKeep("trunk hotfix/*");

        WorkflowMultiBranchProject project = createProject(trait);
        j.submit(openForm(project));

        BitbucketServerAgedRefsTrait reloaded = reloadTrait(project);
        assertEquals(45, reloaded.getRetentionDays());
        assertFalse(reloaded.isFilterBranches());
        assertTrue(reloaded.isFilterPullRequests());
        assertTrue(reloaded.isFilterTags());
        assertEquals("trunk hotfix/*", reloaded.getAlwaysKeep());
    }

    @Test
    public void clearedAlwaysKeepStaysEmpty() throws Exception {
        WorkflowMultiBranchProject project = createProject(new BitbucketServerAgedRefsTrait(30));

        HtmlForm form = openForm(project);
        assertEquals(
                BitbucketServerAgedRefsTrait.DescriptorImpl.DEFAULT_ALWAYS_KEEP,
                form.getInputByName("_.alwaysKeep").getValue());
        form.getInputByName("_.alwaysKeep").setValue("");
        j.submit(form);
        assertEquals("", reloadTrait(project).getAlwaysKeep());

        // Beim erneuten Öffnen darf der Standardwert nicht wieder erscheinen.
        HtmlForm reopened = openForm(project);
        assertEquals("", reopened.getInputByName("_.alwaysKeep").getValue());
        j.submit(reopened);
        assertEquals("", reloadTrait(project).getAlwaysKeep());
    }

    @Test
    public void newBehaviourStartsWithDefaults() throws Exception {
        HtmlForm form = openForm(createProject());
        HtmlElementUtil.click(form.getFirstByXPath(
                "//div[@descriptorid='" + BitbucketSCMSource.class.getName() + "']//button[@suffix='traits']"));
        HtmlPage page = (HtmlPage) form.getPage();
        HtmlElementUtil.click(page.getFirstByXPath(
                "//button[contains(@class,'jenkins-dropdown__item') and contains(.,'Filter by ref age')]"));

        assertEquals("30", form.getInputByName("_.retentionDays").getValue());
        assertTrue(form.getInputByName("_.filterBranches").isChecked());
        assertFalse(form.getInputByName("_.filterPullRequests").isChecked());
        assertFalse(form.getInputByName("_.filterTags").isChecked());
        assertEquals(
                BitbucketServerAgedRefsTrait.DescriptorImpl.DEFAULT_ALWAYS_KEEP,
                form.getInputByName("_.alwaysKeep").getValue());
    }

    /** Ohne konfigurierten Bitbucket-Server führt die Source keine REST-Abfragen aus. */
    private WorkflowMultiBranchProject createProject(SCMSourceTrait... traits) throws Exception {
        WorkflowMultiBranchProject project = j.createProject(WorkflowMultiBranchProject.class);
        project.getSourcesList()
                .add(new BranchSource(
                        new BitbucketSCMSource("source", null, null, List.of(traits), "PROJ", "repo", null, null)));
        project.save();
        return project;
    }

    private HtmlForm openForm(WorkflowMultiBranchProject project) throws Exception {
        return j.createWebClient().getPage(project, "configure").getFormByName("config");
    }

    /** Liest den Job neu aus der {@code config.xml}, unabhängig vom Objekt im Speicher. */
    private BitbucketServerAgedRefsTrait reloadTrait(WorkflowMultiBranchProject project) throws Exception {
        WorkflowMultiBranchProject reloaded =
                (WorkflowMultiBranchProject) Items.load(project.getParent(), project.getRootDir());
        BitbucketSCMSource source = (BitbucketSCMSource) reloaded.getSCMSource("source");
        assertEquals(1, source.getTraits().size());
        return (BitbucketServerAgedRefsTrait) source.getTraits().get(0);
    }
}
