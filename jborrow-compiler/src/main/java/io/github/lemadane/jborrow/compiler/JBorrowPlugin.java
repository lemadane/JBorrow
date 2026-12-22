package io.github.lemadane.jborrow.compiler;

import com.sun.source.util.*;
import java.nio.file.Path;
import java.util.*;

/** javac entry point; all analysis uses public compiler APIs after attribution. */
public final class JBorrowPlugin implements Plugin {
    @Override public String getName() { return "JBorrow"; }

    @Override public void init(JavacTask task, String... arguments) {
        VerificationMode mode = VerificationMode.STRICT;
        Path report = null;
        for (String arg : arguments) {
            if (arg.startsWith("mode=")) mode = VerificationMode.valueOf(arg.substring(5));
            else if (arg.startsWith("report=")) report = Path.of(arg.substring(7));
            else throw new IllegalArgumentException("Unknown JBorrow option: " + arg);
        }
        var diagnostics = new Diagnostics(Trees.instance(task), mode, report);
        var visited = new HashSet<javax.lang.model.element.Element>();
        task.addTaskListener(new TaskListener() {
            @Override public void finished(TaskEvent event) {
                if (event.getKind() == TaskEvent.Kind.ANALYZE && visited.add(event.getTypeElement())) {
                    var path = Trees.instance(task).getPath(event.getTypeElement());
                    if (path != null) new BorrowChecker(task, diagnostics).scan(path, null);
                }
                if (event.getKind() == TaskEvent.Kind.COMPILATION) diagnostics.writeReport();
            }
        });
    }
}
