# tSAPRFCTableInput

Reads the rows of one SAP table or view and delivers them as flow. Part of the [tSAPRFC suite](tSAPRFC.md).

> **Applies to:** component version 4.1 (`pom.xml`), code state December 2026.
> The column *Input* of the tables is explained in [Parameter input kinds](tSAPRFC.md#parameter-input-kinds).

## Contents

1. [How it works](#how-it-works)
2. [Basic settings](#basic-settings)
3. [Advanced settings](#advanced-settings)
4. [Schema](#schema)
5. [Filter](#filter)
6. [Data types](#data-types)
7. [Reading large tables](#reading-large-tables)
8. [Using one connection several times](#using-one-connection-several-times)
9. [Return values](#return-values)
10. [Known limitations](#known-limitations)
11. [Troubleshooting](#troubleshooting)

## How it works

- The component calls the SAP function module `RFC_READ_TABLE` with the table name, the columns of the schema and the filter.
- SAP delivers every row as text. The component splits it into the columns and converts the values into the types of the schema.
- It is a start component without input flow. It can be used as main flow, as lookup and within an iteration.
- Every problem (query rejected by SAP, value not convertible, incomplete result) stops the job with an exception.

![Settings of tSAPRFCTableInput](tSAPRFCTableInput_real_live_job_design.png)

## Basic settings

| Setting (UI label) | Internal name | Input | Required | Default | Description |
|---|---|---|---|---|---|
| SAP Connection | `CONNECTION` | Component list | yes | – | The [tSAPRFCConnection](tSAPRFCConnection.md) to use. It must have been executed before. |
| Schema | `SCHEMA` | Schema | yes | – | Columns to read, see [Schema](#schema). |
| SAP Table | `TABLE` | Java code (String) | yes | – | Name of the table or view, for example `"FEBKO"`. Use upper case. |
| Filter | `FILTER` | Java code (String) | no | – | Where condition, see [Filter](#filter). Empty: all rows. |
| Start Row | `START_ROW` | Java code (Integer) | no | – | Number of rows to skip: `100` starts with row 101. Empty or `0`: no rows are skipped. |
| Max Rows | `MAX_ROW_COUNT` | Java code (Integer) | no | – | Maximum number of rows to read. Empty or `0`: no limit. |

The note about the SAP Java Connector at the top of the settings applies to jobs with the local driver. With the service, the proxy server needs it.

## Advanced settings

| Setting (UI label) | Internal name | Input | Default | Description |
|---|---|---|---|---|
| Ignore unsupported data type and set these values to null | `IGNORE_UNSUPPORTED_DATATYPES` | Check box | false | On: schema columns of a type which is not [supported](#data-types) are not filled. Off: the job fails at the first row. |
| Read Timeout (s) | `READ_TIMEOUT` | Java code (Integer) | `100` | Longest time in seconds to wait for data from the service. This includes the time SAP needs for the query before the first row arrives, so raise it for slow queries. `0` means no limit. Without effect with the local driver. |

## Schema

Only the columns of the schema are requested from SAP. At least one column is needed and every SAP field can be used only once.

The SAP field name is taken from **Db Column**, not from **Column**. This is important for field names which are not allowed as Java names, for example fields of a customer namespace such as `/KLOE/ASTAT`: enter the SAP name in *Db Column* and a simple name in *Column*.

![Schema with a renamed column](tSAPRFCTableInput_schema.png)

## Filter

The filter is a condition in the syntax of ABAP Open SQL without the word `WHERE`:

```java
"SPRAS = 'E' AND MATNR LIKE 'A%'"
```

- Text literals are set in single quotes.
- SAP expects blanks around operators and brackets: `BUKRS = '6860'`, not `BUKRS='6860'`.
- Values must be given in the internal SAP format: dates as `'20241231'`, and numbers stored as text with their leading zeros (`'0000006392'`).

### Long filters

SAP accepts the condition only in lines of up to **72 characters**. Split a longer filter with a semicolon `;` into parts, and the component passes every part as one line:

```java
"( ANWND = '0001' AND BUKRS = '6860' ; AND EDATE >= '20240101' )" +
" ; OR ( ANWND = '0001' AND BUKRS = '8700' )"
```

- Split between comparisons or within the value list of an `IN`, but not inside a comparison or a text literal.
- Leave a blank before and after the semicolon. The blanks count for the length of the part.
- A semicolon inside single quotes belongs to the text and does not split.
- A part which is too long stops the job. The message names the affected part.

## Data types

| Schema type | Accepted values |
|---|---|
| String | Every value. Leading and trailing blanks are removed. |
| Integer | Whole numbers, leading zeros are allowed. |
| Long, Short | Whole numbers without grouping characters. |
| BigDecimal, Double | Numbers with a decimal point, `1234.50` |
| Float | Numbers with a decimal point |
| Boolean | true: `X`, `1`, `true`, `yes`, `y`, `ja`, `j`, `ok`. false: `0`, `false`, `no`, `n`, `nein`. Upper and lower case are equal. |
| Date | See below |

All other types (Byte, byte[], Character, Object, List, ...) are not supported.

**Empty values** become `null` for every type. Mark the columns as *Nullable*: an empty value in a not nullable Integer, Long or other primitive column stops the job. A Boolean column of an SAP flag is `true` for `X` and `null` (not `false`) for a blank.

**Negative numbers:** SAP often writes the minus sign at the end (`100.00-`). All number types accept it there and at the start.

**Dates:** The value is read with the *Date Pattern* of the column. If it does not fit, common patterns including the SAP format `yyyyMMdd` are tried.

- The empty SAP date `00000000` (and the empty time stamp `00000000000000`) becomes `null`.
- SAP times (`101530`) need the pattern `"HHmmss"`. Without it they are read as a wrong date. Reading them as String is the safer choice.

## Reading large tables

- Request only the columns you need and filter in SAP instead of in the job.
- With the local driver the complete result is held in the memory of the job; with the service it is held in the memory of the proxy server and streamed to the job.
- To read in blocks, use *Start Row* and *Max Rows* in a loop. `RFC_READ_TABLE` does not guarantee an order of the rows, so rows can be missed or read twice if the data changes meanwhile. Blocks built by the filter, for example by year or company code, are safer.

## Using one connection several times

Any number of tSAPRFCTableInput can use the same connection: one after the other, as lookups, nested (*Reload at each row* or tFlowToIterate) or in parallel. With the connection type *Open Source SAP RFC Service* every query uses its own HTTP connection.

Nested reading runs one SAP query per row. A lookup which is loaded once is usually much faster.

## Return values

| Return value | Type | Available | Description |
|---|---|---|---|
| `NB_LINE` | Integer | after the component | Number of rows read |
| `QUERY_DESC` | String | after the query was executed | Description of the query for troubleshooting. Local driver: the function with its parameters. Service: the JSON request. The SAP password is masked. |
| `RAW_DATA` | String | in the flow | The current row as received. Local driver: text with escaped delimiter. Service: JSON array. |

Example: `((Integer) globalMap.get("tSAPRFCTableInput_1_NB_LINE"))`

## Known limitations

These come from the SAP function `RFC_READ_TABLE`:

- All requested columns of a row together may have up to 512 characters. Read wide tables with several components and join the results by the key.
- Only one table or view per query: no joins, aggregations or sorting.
- Some field types, such as floating point numbers and long texts, cannot be read or only partly. This depends on the SAP release.

Rows in which all requested columns are empty stop the job: with `Got no result data string` (local driver) or because of an incomplete result stream (service). Include a key column to avoid this.

## Troubleshooting

| Symptom | Cause and solution |
|---|---|
| `No Destination available from referenced component: ...` | The tSAPRFCConnection was not executed before. |
| `The filter expression: ... contains a part with a length of ...` | Split the filter with `;`, see [Long filters](#long-filters). |
| `TABLE_NOT_AVAILABLE` | Table name wrong or not active in SAP. |
| `FIELD_NOT_VALID` | A name in *Db Column* does not exist in the table. |
| `OPTION_NOT_VALID` | Syntax error in the filter. Often blanks around operators are missing. |
| `NOT_AUTHORIZED` | The SAP user may not read this table. |
| `DATA_BUFFER_EXCEEDED` | The requested columns are wider than 512 characters. |
| `Convert field: row1.... failed` | The value does not fit to the schema type. The message contains the value and the row number. See [Data types](#data-types). |
| `... data type: ... is not supported` | Change the type in the schema or use *Ignore unsupported data type*. |
| `Read timed out` | Raise *Read Timeout (s)*. If SAP did not answer at all, the query was repeated 3 times before this error. |
| `The result stream ended before the end marker ...` | The connection to the service broke or the service failed while sending the rows. Check the log of the service. |
| An error is reported only after several seconds | The service answers most query errors with status 500, and those requests are repeated 3 times with a pause of 2 seconds. |
