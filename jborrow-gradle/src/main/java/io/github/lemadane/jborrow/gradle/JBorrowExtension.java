package io.github.lemadane.jborrow.gradle;

/** Build-wide javac verification options. Runtime checks add an optional API, not bytecode instrumentation. */
public class JBorrowExtension {
    private boolean enabled = true;
    private String mode = "STRICT";
    private boolean runtimeChecks;
    private boolean report = true;
    private String version = "0.1.0-SNAPSHOT";
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean value) { enabled = value; }
    public String getMode() { return mode; }
    public void setMode(String value) { mode = value; }
    public boolean isRuntimeChecks() { return runtimeChecks; }
    public void setRuntimeChecks(boolean value) { runtimeChecks = value; }
    public boolean isReport() { return report; }
    public void setReport(boolean value) { report = value; }
    public String getVersion() { return version; }
    public void setVersion(String value) { version = value; }
}
