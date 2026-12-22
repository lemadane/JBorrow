package io.github.lemadane.jborrow.compiler;

import com.sun.source.tree.Tree;
import com.sun.source.util.*;
import javax.tools.Diagnostic;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;

final class Diagnostics {
    private final Trees trees;
    private final VerificationMode mode;
    private final Path report;
    private final Set<String> emitted = new HashSet<>();
    private final List<String> entries = new ArrayList<>();

    Diagnostics(Trees trees, VerificationMode mode, Path report) {
        this.trees = trees; this.mode = mode; this.report = report;
    }

    void error(TreePath path, Tree tree, String code, String message) {
        var unit = path.getCompilationUnit();
        long offset = trees.getSourcePositions().getStartPosition(unit, tree);
        String file = unit.getSourceFile().toUri().toString();
        if (!emitted.add(file + ":" + offset + ":" + code)) return;
        var kind = mode == VerificationMode.STRICT ? Diagnostic.Kind.ERROR : Diagnostic.Kind.WARNING;
        String detail = code + ": " + message;
        if (mode == VerificationMode.COMPATIBILITY) detail += " [compatibility: ownership guarantee unavailable]";
        trees.printMessage(kind, detail, tree, unit);
        long line = offset < 0 ? -1 : unit.getLineMap().getLineNumber(offset);
        long column = offset < 0 ? -1 : unit.getLineMap().getColumnNumber(offset);
        entries.add("{\"code\":" + quote(code) + ",\"severity\":" + quote(kind.name())
            + ",\"file\":" + quote(file) + ",\"line\":" + line + ",\"column\":" + column
            + ",\"message\":" + quote(message) + "}");
    }

    void writeReport() {
        if (report == null) return;
        try {
            Path parent = report.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            Files.writeString(report, "{\"schemaVersion\":1,\"mode\":" + quote(mode.name())
                + ",\"diagnostics\":[" + String.join(",", entries) + "]}\n");
        } catch (IOException e) { throw new IllegalStateException("Cannot write JBorrow report " + report, e); }
    }

    private static String quote(String text) {
        var result = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> { if (c < 32) result.append(String.format("\\u%04x", (int)c)); else result.append(c); }
            }
        }
        return result.append('"').toString();
    }
}
