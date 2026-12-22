package io.github.lemadane.jborrow.gradle;

import org.gradle.api.*;
import org.gradle.api.tasks.compile.JavaCompile;
import java.util.Set;

/** Activates javac's explicit -Xplugin option; a missing compiler plugin fails the build. */
public final class JBorrowGradlePlugin implements Plugin<Project> {
    @Override public void apply(Project project) {
        var extension = project.getExtensions().create("jborrow", JBorrowExtension.class);
        project.getPluginManager().apply("java");
        project.afterEvaluate(evaluated -> {
            String prefix = "io.github.lemadane:";
            project.getDependencies().add("compileOnly", prefix + "jborrow-annotations:" + extension.getVersion());
            project.getDependencies().add("testCompileOnly", prefix + "jborrow-annotations:" + extension.getVersion());
            if (extension.isRuntimeChecks())
                project.getDependencies().add("implementation", prefix + "jborrow-runtime:" + extension.getVersion());
            if (!extension.isEnabled()) return;
            if (!Set.of("STRICT", "WARN", "COMPATIBILITY").contains(extension.getMode()))
                throw new GradleException("Unknown JBorrow mode: " + extension.getMode());
            project.getDependencies().add("annotationProcessor", prefix + "jborrow-compiler:" + extension.getVersion());
            project.getDependencies().add("testAnnotationProcessor", prefix + "jborrow-compiler:" + extension.getVersion());
            project.getTasks().withType(JavaCompile.class).configureEach(task -> {
                String argument = "-Xplugin:JBorrow mode=" + extension.getMode();
                if (extension.isReport()) {
                    var report = project.getLayout().getBuildDirectory().file("reports/jborrow/" + task.getName() + ".json").get().getAsFile();
                    if (report.getPath().chars().anyMatch(Character::isWhitespace))
                        throw new GradleException("javac plugin report paths cannot contain whitespace; set jborrow.report=false or use a path without spaces");
                    argument += " report=" + report.getAbsolutePath();
                    task.getOutputs().file(report);
                }
                task.getOptions().getCompilerArgs().add(argument);
                // javac plugins maintain cross-method state: compile the complete source set.
                task.getOptions().setIncremental(false);
                task.getOptions().setFork(true);
            });
        });
    }
}
