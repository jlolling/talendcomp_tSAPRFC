# tSAPRFC component suite

Talend components to read tables of a SAP system through RFC. They use the function module `RFC_READ_TABLE`, which is part of every SAP system, so nothing has to be installed in SAP.

> **Applies to:** component version 4.2 (`pom.xml`), code state December 2026.

| Component | Purpose |
|---|---|
| [tSAPRFCConnection](tSAPRFCConnection.md) | Sets up and checks the connection to the SAP system. Needed in every job. |
| [tSAPRFCTableInput](tSAPRFCTableInput.md) | Reads columns and rows of one SAP table or view as flow. |
| [tSAPRFCClose](tSAPRFCClose.md) | Releases the connection at the end of the job. |

## Contents

1. [Connection types](#connection-types)
2. [Installation](#installation)
3. [Prerequisites in SAP](#prerequisites-in-sap)
4. [Quick start](#quick-start)
5. [Parameter input kinds](#parameter-input-kinds)
6. [Example job](#example-job)
7. [Logging](#logging)

## Connection types

The setting *Connection Type* of tSAPRFCConnection decides how the job reaches SAP. The other components work the same way with both types.

| | Open Source SAP RFC Service | Local SAP JCo driver (deprecated) |
|---|---|---|
| Path | Job → HTTP → [SAPRFCProxyServer](https://github.com/jlolling/SAPRFCProxyServer) → SAP | Job → SAP |
| SAP JCo (`sapjco3.jar` and native library) | used on the proxy server only | used on every machine which runs the job |
| Network access to SAP | only for the proxy server | for every machine which runs the job |
| Result | read as a stream | held completely in the memory of the job |

The service is the recommended way. The local driver is the default of the component, so the type must be changed in new jobs.

## Installation

1. The components need **Java 17** in the Studio and in the job runtime (Talend 8 or [Talaxie](https://talaxie.github.io/)).
2. Download the zip file from the [releases](https://github.com/jlolling/talendcomp_tSAPRFC/releases) and unpack the three component folders into the user component folder of your Studio. Alternatively build them with `mvn clean install`.
3. Restart the Studio. The components are in the palette under **Business/SAP**.
4. Get the SAP Java Connector 3 from the [SAP support portal](https://support.sap.com/en/product/connectors/jco.html). SAP does not allow redistributing it, therefore it is not part of the release.
   - **Service:** put `sapjco3.jar` and the native library next to the jar of the SAPRFCProxyServer and start the service, see its [README](https://github.com/jlolling/SAPRFCProxyServer). Its default port is 9999.
   - **Local driver:** install `sapjco3.jar` in the *Modules* view of the Studio. The native library (`sapjco3.dll`, `libsapjco3.so`, ...) must be found by the Java process which runs the job, for example through `java.library.path`.

tSAPRFCConnection lists `sapjco3.jar` as module regardless of the connection type, so the Studio can ask for it in jobs using the service as well.

Only tSAPRFCConnection brings the libraries of the suite. The other components rely on it and do not work in a job without it.

## Prerequisites in SAP

The SAP user needs the permission to log on through RFC, to call `RFC_READ_TABLE` and to read the tables. Typically these are the authorization objects `S_RFC` and `S_TABU_DIS` or `S_TABU_NAM`. Ask your SAP administrator for a technical user.

## Quick start

1. Place a **tSAPRFCConnection** and fill in client, user, password, host name and system number. Set *Connection Type* to *Open Source SAP RFC Service* and *URL of Open Source SAP RFC Service* to `"http://localhost:9999"`.
2. Place a **tSAPRFCTableInput** in the next subjob (*OnSubjobOk*) and choose the connection.
3. Set *SAP Table* to `"MAKT"` (material descriptions) and *Filter* to `"SPRAS = 'E'"`.
4. Edit the schema: `MATNR`, `SPRAS` and `MAKTX`, all of type String.
5. Connect the output with a tLogRow.
6. Place a **tSAPRFCClose** in the last subjob and choose the connection.

## Parameter input kinds

The column *Input* in the tables of the component pages names the kind of field:

| Input | Meaning |
|---|---|
| **Java code** (type) | The content is put into the generated job code as Java expression of the given type: text in double quotes (`"MAKT"`), numbers without. Context variables, `globalMap` values and method calls are possible (`context.sap_host`). |
| **Closed list** | Selection of predefined values. |
| **Component list** | Selection of a component of the job. |
| **Check box** | On or off. |
| **Schema** | Columns of the output flow. |

Closed lists, component lists, check boxes and schemas are fixed when the job is generated.

## Example job

A job which reads three SAP tables over one connection, joins them and writes a file:

![Job design with tSAPRFCConnection and three tSAPRFCTableInput](tSAPRFC_real_live_job_design.png)

The lookups are read one after the other before the main flow starts, and all of them share the connection.

## Logging

With the connection type *Open Source SAP RFC Service* the components log through Log4j 2 with the logger `de.jlo.talendcomp.sap.http.HttpClient`: repeated requests as `WARN`, the requests as `DEBUG` (the SAP password is masked). The Log4j 2 libraries are not part of the components; they must be provided by the job.
