# tSAPRFCConnection

Sets up the connection to a SAP system for the other components of the [tSAPRFC suite](tSAPRFC.md) and checks it.

> **Applies to:** component version 4.3 (`pom.xml`), code state December 2026.
> The column *Input* of the table is explained in [Parameter input kinds](tSAPRFC.md#parameter-input-kinds).

## How it works

- The component connects to a SAP application server directly or through a SAP message server (load balancing).
- It uses the [SAPRFCProxyServer](https://github.com/jlolling/SAPRFCProxyServer) or the local SAP JCo driver, see [Connection types](tSAPRFC.md#connection-types).
- It sends a ping to the SAP system. With the service the time to wait for the answer is limited by *Ping Timeout (s)*. If SAP or the service cannot be reached or the logon fails, the component fails at once.
- [tSAPRFCTableInput](tSAPRFCTableInput.md) and [tSAPRFCClose](tSAPRFCClose.md) refer to the connection by the name of this component.
- It has no data flow. Place it in a subjob of its own at the start of the job and continue with *OnSubjobOk*.

## Basic settings

| Setting (UI label) | Internal name | Input | Default | Description |
|---|---|---|---|---|
| Property Type | `PROPERTY` | Built-In or Repository | Built-In | With *Repository* the settings are taken from a SAP connection of the Studio metadata. Not all settings are covered, see below. |
| Server Type | `SERVERTYPE` | Closed list: *Application Server* (`APPLICATIONSERVER`), *Message Server* (`MESSAGESERVER`) | Application Server | Kind of SAP server to connect to. |
| Client | `CLIENT` | Java code (String) | – | SAP client, for example `"100"`. |
| Userid | `USERID` | Java code (String) | – | SAP user. |
| Password | `PASSWORD` | Password (String) | – | Password of the SAP user. |
| Language | `LANGUAGE` | Java code (String) | `"EN"` | Logon language. |
| Host name | `HOSTNAME` | Java code (String) | – | Host name or IP address of the application server or message server. With the service it must be reachable from the proxy server. |
| System number | `SYSTEMNUMBER` | Java code (String) | – | Two digits in quotes, for example `"00"`. Only visible with *Application Server*. |
| R3 name | `R3NAME` | Java code (String) | – | Optional. Name of the SAP system (R/3 name, system ID), for example `"PRD"`. Not used for the connection, only to document which system is read (data lineage, e.g. tAnalyseTalendJobs delivers it as DATABASE). Only visible with *Application Server*. |
| System ID | `SYSTEMID` | Java code (String) | – | Name of the SAP system (R/3 name), for example `"PRD"`. Only visible with *Message Server*. |
| Group Name | `GROUPNAME` | Java code (String) | `"Public"` | Logon group. Only visible with *Message Server*. |
| Connection Type | `CONNECTION_METHOD` | Closed list: *Open Source SAP RFC Service* (`PROXY_SERVICE`), *Local SAP JCo driver (deprecated)* (`LOCAL_SAP_JCO_LIB`) | Local SAP JCo driver | Way to SAP, see [Connection types](tSAPRFC.md#connection-types). |
| URL of Open Source SAP RFC Service | `PROXY_SERVICE_URL` | Java code (String) | `"http://localhost:9999"` | Base URL of the service without an endpoint. Only visible with *Open Source SAP RFC Service*. |

All visible settings except *R3 name* are required. *Server Type*, *System ID*, *Group Name*, *Connection Type* and the URL are not filled from the repository and must be set in the component.

## Advanced settings

| Setting (UI label) | Internal name | Input | Default | Description |
|---|---|---|---|---|
| Ping Timeout (s) | `PING_TIMEOUT` | Java code (Integer) | `30` | Longest time in seconds to wait for the answer of the connection check. Raise it if the logon to SAP is slow. `0` means no limit, empty means the default. A check which runs into the timeout is repeated, see [Retries](#retries). Only visible with *Open Source SAP RFC Service*. |

The component has no return values.

## Security

With *Open Source SAP RFC Service* every request contains the SAP user and the password. Use the service over an unencrypted `http://` URL only on the same machine or in a protected network. Otherwise put a reverse proxy with TLS in front of it and use a `https://` URL. The component cannot log on to the service itself (no HTTP authentication), so restrict the access by network rules.

Use context variables for user and password instead of literals.

## Retries

With *Open Source SAP RFC Service* a request is repeated up to 3 times with a pause of 2 seconds if the service cannot be reached, does not answer in time or answers with a server error (5xx). The job continues or fails after that. Other errors, for example a rejected logon (400), fail at once. The local driver does not repeat requests.

## Known limitations

- Additional JCo properties (SAP router, SNC, ...) cannot be set.

## Troubleshooting

| Symptom | Cause and solution |
|---|---|
| `Connection check (ping) failed: ...` | SAP or the service is not reachable, or the logon was rejected. The message contains the reason. |
| `Connection check (ping) failed: Connection refused ... No retry left` | The SAPRFCProxyServer does not run or the URL is wrong. Open `<URL>/ping` in a browser: the answer must be `pong`. |
| `Connection check (ping) failed: Read timed out` | SAP or the service needs too long for the logon. Raise *Ping Timeout (s)*. |
| `Classes from sapjco3.jar not available.` | *Local SAP JCo driver* is used, but `sapjco3.jar` is not installed as module. |
| `UnsatisfiedLinkError` or a message about the native library `sapjco3` | The native library is missing or does not fit to the operating system or processor. |
| `user not set!`, `host not set!`, ... | Only with the local driver: the expression of this setting delivers `null`, for example because of an empty context variable. |
