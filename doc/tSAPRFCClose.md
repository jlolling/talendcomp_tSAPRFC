# tSAPRFCClose

Releases the connection set up by a [tSAPRFCConnection](tSAPRFCConnection.md). Part of the [tSAPRFC suite](tSAPRFC.md).

> **Applies to:** component version 4.1 (`pom.xml`), code state December 2026.

## How it works

- With the connection type *Open Source SAP RFC Service* the HTTP connections to the service are closed, including those of queries which are still running.
- With *Local SAP JCo driver* the component does nothing: SAP JCo manages its connections itself. It can stay in the job, so that the connection type can be changed later.
- If the connection was never set up, the component does nothing and does not fail.

Place it in the last subjob, after all [tSAPRFCTableInput](tSAPRFCTableInput.md) using the connection.

## Basic settings

| Setting (UI label) | Internal name | Input | Required | Description |
|---|---|---|---|---|
| SAP Connection | `CONNECTION` | [Component list](tSAPRFC.md#parameter-input-kinds) | yes | The tSAPRFCConnection to close. |

The component has no advanced settings and no return values.
