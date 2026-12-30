package io.jenkins.plugins.bitbucketserveragedrefs;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.rules.ExternalResource;

/**
 * Simulierter Bitbucket Server mit einem Repository. Beantwortet die REST-Aufrufe, die das Atlassian-Plugin bei
 * einem Scan ausführt, und merkt sich die Abfragen nach Commits.
 */
class BitbucketServerStub extends ExternalResource {

    static final String PROJECT = "PROJ";
    static final String REPOSITORY = "repo";

    private static final String API = "/rest/api/1.0";
    private static final String PROJECT_JSON = "{'key':'PROJ','name':'PROJ'}";
    private static final String REPOSITORY_JSON = "{'id':1,'name':'repo','slug':'repo','state':'AVAILABLE','project':"
            + PROJECT_JSON + ",'links':{'clone':[{'name':'http','href':'http://localhost/scm/proj/repo.git'}],"
            + "'self':[{'href':'http://localhost/projects/PROJ/repos/repo/browse'}]}}";
    private static final Pattern UNTIL = Pattern.compile("(?:^|&)until=([^&]+)");

    private final List<String> branches = Collections.synchronizedList(new ArrayList<>());
    private final List<String> pullRequests = Collections.synchronizedList(new ArrayList<>());
    private final List<String> tags = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, Long> commitDates = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, Integer> commitErrors = Collections.synchronizedMap(new HashMap<>());
    private final List<String> commitQueries = Collections.synchronizedList(new ArrayList<>());

    private HttpServer server;

    @Override
    protected void before() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    @Override
    protected void after() {
        server.stop(0);
    }

    String getUrl() {
        return "http://" + server.getAddress().getAddress().getHostAddress() + ":"
                + server.getAddress().getPort();
    }

    void addBranch(String name, String commit) {
        branches.add("{'id':'refs/heads/" + name + "','displayId':'" + name + "','type':'BRANCH','latestCommit':'"
                + commit + "','isDefault':false}");
    }

    /** Das Änderungsdatum des Pull Requests ist immer aktuell, damit ein Test auffällt, der es statt des Commits prüft. */
    void addPullRequest(int id, String commit) {
        String ref = "'repository':" + REPOSITORY_JSON + ",'latestCommit':'" + commit + "'}";
        pullRequests.add("{'id':" + id + ",'state':'OPEN','title':'Title','updatedDate':" + System.currentTimeMillis()
                + ",'fromRef':{'id':'refs/heads/pr" + id + "','displayId':'pr" + id + "'," + ref
                + ",'toRef':{'id':'refs/heads/main','displayId':'main'," + ref + "}");
    }

    void addTag(String name, String commit) {
        tags.add("{'id':'refs/tags/" + name + "','displayId':'" + name + "','type':'TAG','latestCommit':'" + commit
                + "'}");
    }

    void setCommitDate(String commit, long committerTimestamp) {
        commitDates.put(commit, committerTimestamp);
    }

    void failCommit(String commit, int status) {
        commitErrors.put(commit, status);
    }

    /** Liefert die seit dem letzten Aufruf abgefragten Commits. */
    List<String> takeCommitQueries() {
        synchronized (commitQueries) {
            List<String> result = new ArrayList<>(commitQueries);
            commitQueries.clear();
            return result;
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String repository = API + "/projects/" + PROJECT + "/repos/" + REPOSITORY;
        String path = exchange.getRequestURI().getPath();
        if (!"GET".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "{}");
        } else if (path.equals(API + "/projects")) {
            respond(exchange, 200, page(List.of(PROJECT_JSON)));
        } else if (path.equals(API + "/repos")) {
            respond(exchange, 200, page(List.of(REPOSITORY_JSON)));
        } else if (path.equals(repository + "/branches")) {
            respond(exchange, 200, page(branches));
        } else if (path.equals(repository + "/pull-requests")) {
            respond(exchange, 200, page(pullRequests));
        } else if (path.equals(repository + "/tags")) {
            respond(exchange, 200, page(tags));
        } else if (path.equals(repository + "/browse/Jenkinsfile")) {
            respond(exchange, 200, "{'type':'FILE'}");
        } else if (path.equals(repository + "/commits")) {
            respondWithCommit(exchange);
        } else {
            respond(exchange, 404, "{}");
        }
    }

    private void respondWithCommit(HttpExchange exchange) throws IOException {
        Matcher until = UNTIL.matcher(exchange.getRequestURI().getQuery());
        if (!until.find()) {
            respond(exchange, 400, "{}");
            return;
        }
        String commit = until.group(1);
        commitQueries.add(commit);
        Long date = commitDates.get(commit);
        if (commitErrors.containsKey(commit)) {
            respond(exchange, commitErrors.get(commit), "{}");
        } else if (date == null) {
            respond(exchange, 404, "{}");
        } else {
            respond(
                    exchange,
                    200,
                    page(List.of("{'id':'" + commit + "','displayId':'" + commit + "','committerTimestamp':" + date
                            + ",'message':'Message'}")));
        }
    }

    private static String page(List<String> values) {
        return "{'size':" + values.size() + ",'limit':1000,'start':0,'isLastPage':true,'values':["
                + String.join(",", values) + "]}";
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        try (exchange) {
            byte[] body = json.replace('\'', '"').getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
        }
    }
}
