package hudson.slaves;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.instanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import hudson.model.TaskListener;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.LogRecorder;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class SimpleScheduledRetentionStrategyTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    /**
     * The help of "Keep online while builds are running" was set on the checkbox, which has no help attribute, so it
     * was never shown.
     */
    @Test
    void keepUpWhenActiveHasHelp() throws Exception {
        DumbSlave agent = j.createSlave();
        agent.setRetentionStrategy(new SimpleScheduledRetentionStrategy("H 8 * * *", 60, true));

        try (JenkinsRule.WebClient wc = j.createWebClient()) {
            HtmlPage page = wc.goTo("computer/" + agent.getNodeName() + "/configure");
            String url = "help/system-config/master-slave/demand/keepUpWhenActive.html";
            assertNotNull(page.querySelector("a.jenkins-help-button[helpURL='" + j.contextPath + "/" + url + "']"));
            String help = wc.goTo(url, "text/html").getWebResponse().getContentAsString();
            assertFalse(help.isBlank());
        }
    }

    @Test
    void logsWarningWhenScheduledLaunchFails() throws Exception {
        DumbSlave agent = new DumbSlave("scheduled-agent", j.createTmpDir().getPath(), new ComputerLauncher() {
            @Override
            public void launch(SlaveComputer computer, TaskListener listener) throws IOException {
                throw new IOException("simulated launch failure");
            }
        });
        SimpleScheduledRetentionStrategy strategy = new SimpleScheduledRetentionStrategy("* * * * *", 5, false);
        agent.setRetentionStrategy(strategy);
        j.jenkins.addNode(agent);

        SlaveComputer computer = (SlaveComputer) agent.toComputer();
        assertNotNull(computer);

        try (var logRecorder = new LogRecorder()
                .record(SimpleScheduledRetentionStrategy.class, Level.WARNING)
                .capture(10)) {
            strategy.check(computer);
            await().atMost(10, TimeUnit.SECONDS)
                    .untilAsserted(() -> {
                        assertThat(logRecorder, LogRecorder.recorded(Level.WARNING, containsString("scheduled-agent")));
                        LogRecord record = logRecorder.getRecords().get(0);
                        assertThat(record.getThrown(), instanceOf(ExecutionException.class));
                        assertThat(record.getThrown().getCause().getMessage(), containsString("simulated launch failure"));
                    });
        }
    }
}
