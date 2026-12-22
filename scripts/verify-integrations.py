#!/usr/bin/env python3
"""Black-box Gradle, Maven and javac checks. Uses only a local validation repository."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
REPO = ROOT / 'build/repository'
VERSION = '0.1.0-SNAPSHOT'
GOOD = '''import io.github.lemadane.jborrow.annotations.*;
public final class Main {
  static final class Value { int n; @ReadOnly int read() { return n; } }
  static int work() { @Owned Value v = new Value(); @Borrowed Value r=v; return r.read(); }
}
'''
BAD = GOOD.replace('@Borrowed Value r=v; return r.read();', 'Value alias=v; return 0;')

def run(args, cwd, success=True, code=None):
    result = subprocess.run([str(x) for x in args], cwd=cwd, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if (result.returncode == 0) != success or code and code not in result.stdout:
        raise RuntimeError(f'Unexpected result for {args}\n{result.stdout}')
    return result.stdout

if not REPO.exists():
    raise SystemExit('Run ./gradlew publishAllPublicationsToLocalValidationRepository first')

with tempfile.TemporaryDirectory(prefix='jborrow-integration-') as directory:
    work = Path(directory)
    gradle = work/'gradle'; gradle.mkdir()
    (gradle/'settings.gradle').write_text(f"pluginManagement {{ repositories {{ maven {{ url = uri('{REPO.as_uri()}') }}; gradlePluginPortal() }} }}\nrootProject.name='consumer'\n")
    (gradle/'build.gradle').write_text(f'''plugins {{ id 'io.github.lemadane.jborrow' version '{VERSION}' }}
repositories {{ maven {{ url = uri('{REPO.as_uri()}') }}; mavenCentral() }}
java {{ sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }}
jborrow {{ enabled = true; mode = 'STRICT'; runtimeChecks = false; report = true }}
''')
    source=gradle/'src/main/java/Main.java'; source.parent.mkdir(parents=True); source.write_text(GOOD)
    test_source=gradle/'src/test/java/MainTest.java'; test_source.parent.mkdir(parents=True)
    test_source.write_text(GOOD.replace('class Main ', 'class MainTest '))
    run([ROOT/'gradlew', '--refresh-dependencies', 'compileJava', 'compileTestJava'], gradle)
    report=gradle/'build/reports/jborrow/compileJava.json'
    assert json.loads(report.read_text())['diagnostics'] == []
    source.write_text(BAD)
    run([ROOT/'gradlew', 'compileJava'], gradle, False, 'JB004')
    assert any(d['code']=='JB004' for d in json.loads(report.read_text())['diagnostics'])
    source.write_text(GOOD)
    test_source.write_text(BAD.replace('class Main ', 'class MainTest '))
    run([ROOT/'gradlew', 'compileTestJava'], gradle, False, 'JB004')
    build_file=gradle/'build.gradle'
    build_file.write_text(build_file.read_text().replace('enabled = true','enabled = false'))
    run([ROOT/'gradlew', 'clean', 'compileTestJava'], gradle)
    print('PASS: Gradle main/test verification, JSON, and explicit disable behavior', flush=True)

    maven=work/'maven'; maven.mkdir()
    pom=(ROOT/'jborrow-maven/pom.xml').read_text().replace('file://${project.basedir}/../build/repository',REPO.as_uri())
    (maven/'pom.xml').write_text(pom)
    source=maven/'src/main/java/Main.java';source.parent.mkdir(parents=True);source.write_text(GOOD)
    run(['mvn','-U','-B','-q','compile'],maven)
    source.write_text(BAD)
    run(['mvn','-B','-q','clean','compile'],maven,False,'JB004')
    print('PASS: Maven consumer accepts valid code and rejects aliases', flush=True)

    cli=work/'cli';cli.mkdir();source=cli/'Main.java';source.write_text(GOOD)
    jars=[ROOT/f'jborrow-{module}/build/libs/jborrow-{module}-{VERSION}.jar' for module in ['annotations','core','compiler']]
    cp=os.pathsep.join(str(jar) for jar in jars)
    run(['javac','--release','21','-cp',cp,'-Xplugin:JBorrow',source],cli)
    source.write_text(BAD)
    run(['javac','--release','21','-cp',cp,'-Xplugin:JBorrow',source],cli,False,'JB004')
    run(['javac','--release','21','-cp',str(jars[0]),'-Xplugin:JBorrow',source],cli,False,'plug-in not found')
    print('PASS: javac consumer accepts valid code, rejects aliases, fails when plugin is missing', flush=True)
