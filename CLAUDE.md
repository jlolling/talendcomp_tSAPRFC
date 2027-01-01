# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Talend components to read SAP tables via RFC (SAP JCo or an HTTP proxy, see SAPRFCProxyServer).
User-facing behaviour and parameters are described in `README.md` and the manuals in `doc/`.

## Build

```bash
mvn clean install                      # test, assemble component(s), copy them to ${custom_component_folder}
mvn test -Dtest=SomeTest#someMethod   # single test class or method
```

Java 17 (`<release>17</release>`, since version 4.0); `cimt-talendcomp-maven-plugin` 5.2.1: the components are assembled in the phase `install`, `mvn package` only builds the jar. `custom_component_folder` is defined in `~/.m2/settings.xml`.
`TestDestinationName` references local paths, servers or credentials on the author's machine and will likely fail elsewhere; use `-DskipTests` when they are unavailable. `ping` and `testQueryInTestMode` in `TestTableInput` need a SAPRFCProxyServer in test mode at `localhost:9999` (`SAPRFCProxyServer/start-testmode.sh` with sapjco3-mock 0.3+) and are skipped without it. Template tests use the test dependency `io.github.jlolling:mock-talend-javajet`: `TestTemplates` compiles all javajet files and generates every phase with the defaults from `_java.xml`; `TestTableInputGenerated` generates a job (Connection via proxy, TableInput on `MAKT`, Close) from the real templates and compiles it, running it needs the same proxy and is skipped without it. Use this pattern for new template tests.

## Structure

- `src/main/java` (`de.jlo.talendcomp.sap`): the runtime library. Generated job code calls these classes by fully qualified name.
- `src/main/components/<Name>/`: `<Name>_java.xml` (descriptor), `*.javajet` (code-generation templates), `<Name>_messages.properties` (labels, `LONG_NAME` required) and the icon. A parameter change usually touches all three plus the library.
- Components: tSAPRFCConnection, tSAPRFCTableInput, tSAPRFCClose. Each has its own plugin `<execution>` in `pom.xml`.
  Only tSAPRFCConnection bundles the jars; the others set `noJars` and need a jar-bundling component in the same job.
- `sapjco3.jar` is a `system` dependency (`sapjco3Path` in `~/.m2/settings.xml`) and must never be in the component folder or a release zip (SAP license): `excludeScopes` keeps `system`; the hand-written IMPORT of tSAPRFCConnection (`keepImports`) lets Studio take it as module.
- Generated at `install`, do not hand-edit: the `<IMPORTS>` block and HEADER `VERSION`/`RELEASE_DATE` in `_java.xml`, and jars in the component folders. Bump the version in `pom.xml`.
- `org/apache/http/impl/io/ChunkedInputStream.java` is a patched copy that shadows the Apache HttpCore class.
