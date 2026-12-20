package net.flectone.debugstick.common;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Exports chronological packet timelines and server logs into plain-text ({@code .trace.log})
 * and interactive searchable HTML ({@code .trace.html}) reports.
 */
@NullMarked
public final class TraceDumper {

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceDumper.class);
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault());

    private TraceDumper() {
    }

    public static Path dump(
            Path outputDirectory,
            String testName,
            TestServer server,
            @Nullable Throwable failure
    ) {
        try {
            Files.createDirectories(outputDirectory);
            String sanitized = testName.replaceAll("[^a-zA-Z0-9._-]", "_");
            String baseName = sanitized + "-" + FILE_TIMESTAMP.format(Instant.now());

            List<RecordedPacket> timeline = collectTimeline(server);
            List<String> recentLogs = server.logWatcher().recentLines(200);
            List<String> errors = server.logWatcher().errors();

            Path logFile = outputDirectory.resolve(baseName + ".trace.log");
            Path htmlFile = outputDirectory.resolve(baseName + ".trace.html");

            Files.writeString(logFile, buildPlainTextReport(testName, server, failure, timeline, recentLogs, errors), StandardCharsets.UTF_8);
            Files.writeString(htmlFile, buildHtmlReport(testName, server, failure, timeline, recentLogs, errors), StandardCharsets.UTF_8);

            LOGGER.info("Wrote DebugStick trace reports: {} and {}", logFile.toAbsolutePath(), htmlFile.toAbsolutePath());
            return htmlFile;
        } catch (IOException exception) {
            throw new RuntimeException("Failed to write DebugStick trace dump", exception);
        }
    }

    private static List<RecordedPacket> collectTimeline(TestServer server) {
        List<RecordedPacket> timeline = new ArrayList<>();
        for (TestClient client : server.connectedClients()) {
            timeline.addAll(client.recorder().snapshot());
        }

        timeline.sort(Comparator.comparing(RecordedPacket::timestamp).thenComparingLong(RecordedPacket::sequence));
        return timeline;
    }

    private static String buildPlainTextReport(
            String testName,
            TestServer server,
            @Nullable Throwable failure,
            List<RecordedPacket> timeline,
            List<String> recentLogs,
            List<String> errors
    ) {
        StringBuilder builder = new StringBuilder();
        builder.append("================================================================================\n");
        builder.append("DebugStick Trace Dump\n");
        builder.append("Test:   ").append(testName).append('\n');
        builder.append("Server: ").append(server.platform()).append(' ').append(server.version().releaseName())
                .append(" (").append(server.host()).append(':').append(server.port()).append(")\n");
        builder.append("Time:   ").append(Instant.now()).append('\n');
        builder.append("================================================================================\n\n");

        if (failure != null) {
            builder.append("--- FAILURE ---\n").append(formatStackTrace(failure)).append('\n');
        }

        builder.append("--- PACKET TIMELINE (").append(timeline.size()).append(" packets) ---\n");
        for (RecordedPacket packet : timeline) {
            builder.append(packet.formatLine()).append('\n');
        }

        builder.append("\n--- SERVER LOG TAIL (").append(recentLogs.size()).append(" lines) ---\n");
        for (String line : recentLogs) {
            builder.append(line).append('\n');
        }

        if (!errors.isEmpty()) {
            builder.append("\n--- DETECTED SERVER ERRORS (").append(errors.size()).append(") ---\n");
            for (String error : errors) {
                builder.append(error).append('\n');
            }
        }

        return builder.toString();
    }

    private static String buildHtmlReport(
            String testName,
            TestServer server,
            @Nullable Throwable failure,
            List<RecordedPacket> timeline,
            List<String> recentLogs,
            List<String> errors
    ) {
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">");
        html.append("<title>DebugStick Trace - ").append(escapeHtml(testName)).append("</title>");
        html.append("<style>");
        html.append("body{font-family:ui-monospace,Consolas,monospace;background:#0f172a;color:#e2e8f0;margin:20px;}");
        html.append("h1,h2{color:#38bdf8;} .meta{color:#94a3b8;margin-bottom:16px;}");
        html.append(".fail{background:#450a0a;border:1px solid #ef4444;padding:12px;border-radius:6px;white-space:pre-wrap;}");
        html.append("input{width:100%;padding:8px;margin:10px 0;background:#1e293b;color:#f8fafc;border:1px solid #334155;border-radius:4px;}");
        html.append("table{width:100%;border-collapse:collapse;font-size:12px;}");
        html.append("th,td{padding:5px 8px;border-bottom:1px solid #1e293b;text-align:left;}");
        html.append("th{background:#1e293b;position:sticky;top:0;} .in{color:#4ade80;} .out{color:#facc15;}");
        html.append("pre{background:#020617;padding:12px;border-radius:6px;overflow-x:auto;font-size:12px;}");
        html.append("</style></head><body>");
        html.append("<h1>DebugStick Packet Trace</h1>");
        html.append("<div class=\"meta\">Test: <b>").append(escapeHtml(testName)).append("</b> | Server: <b>")
                .append(server.platform()).append(' ').append(escapeHtml(server.version().releaseName()))
                .append("</b> (").append(escapeHtml(server.host())).append(':').append(server.port())
                .append(") | Packets: ").append(timeline.size())
                .append(" | Server Errors: ").append(errors.size()).append("</div>");

        if (failure != null) {
            html.append("<h2>Failure</h2><div class=\"fail\">").append(escapeHtml(formatStackTrace(failure))).append("</div>");
        }

        html.append("<h2>Packet Timeline</h2>");
        html.append("<input id=\"filter\" placeholder=\"Filter by client, packet name, state, or summary...\" oninput=\"filterRows()\">");
        html.append("<table id=\"packets\"><thead><tr><th>#</th><th>Time</th><th>Client</th><th>Dir</th><th>State</th><th>Packet</th><th>Bytes</th><th>Summary</th></tr></thead><tbody>");

        for (RecordedPacket packet : timeline) {
            boolean inbound = packet.direction() == PacketDirection.INBOUND;
            html.append("<tr><td>").append(packet.sequence()).append("</td>")
                    .append("<td>").append(escapeHtml(packet.timestamp().toString())).append("</td>")
                    .append("<td>").append(escapeHtml(packet.clientName())).append("</td>")
                    .append("<td class=\"").append(inbound ? "in" : "out").append("\">").append(inbound ? "S&rarr;C" : "C&rarr;S").append("</td>")
                    .append("<td>").append(escapeHtml(packet.stateName())).append("</td>")
                    .append("<td>").append(escapeHtml(packet.packetName())).append("</td>")
                    .append("<td>").append(packet.payloadBytes()).append("</td>")
                    .append("<td>").append(escapeHtml(packet.summary() != null ? packet.summary() : "")).append("</td>")
                    .append("</tr>");
        }

        html.append("</tbody></table>");
        html.append("<h2>Server Log Tail (").append(recentLogs.size()).append(" lines)</h2><pre>");
        for (String line : recentLogs) {
            html.append(escapeHtml(line)).append('\n');
        }

        html.append("</pre><script>function filterRows(){const q=document.getElementById('filter').value.toLowerCase();");
        html.append("for(const r of document.querySelectorAll('#packets tbody tr')){r.style.display=r.textContent.toLowerCase().includes(q)?'':'none';}}</script></body></html>");
        return html.toString();
    }

    private static String formatStackTrace(Throwable failure) {
        StringWriter writer = new StringWriter();
        failure.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

}
