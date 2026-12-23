# Talend Component Suite tSAPRFC*

Components to read tables of a SAP system through RFC, either with the [SAPRFCProxyServer](https://github.com/jlolling/SAPRFCProxyServer) or with the local SAP JCo driver.

* [tSAPRFCConnection](doc/tSAPRFCConnection.md) - sets up and checks the connection to the SAP system
* [tSAPRFCTableInput](doc/tSAPRFCTableInput.md) - reads the rows of a SAP table as flow
* [tSAPRFCClose](doc/tSAPRFCClose.md) - releases the connection

The components can be downloaded in the [release section](https://github.com/jlolling/talendcomp_tSAPRFC/releases) of this repository. The SAP library `sapjco3.jar` is not included and must be obtained from SAP.

Please refer to the [documentation](doc/tSAPRFC.md) for installation, connection types and a quick start.

If the SAP table has field names with `/` or spaces, set the actual SAP field name as *Db Column* in the schema and use a simple name as *Column*, see [Schema](doc/tSAPRFCTableInput.md#schema).

## Compatibility
The components work with Talend Studio and with [Talaxie](https://talaxie.github.io/) ([talaxie.deilink.fr](https://talaxie.deilink.fr)), the open source alternative to Talend Studio.
