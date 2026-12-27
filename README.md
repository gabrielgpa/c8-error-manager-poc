# Error Manager

This Spring Boot worker demonstrates how Camunda 8 handles BPMN errors, job
retries, and incidents. The `validate-variables` job uses the integer process
variable `number_value` to select a scenario.

## Run locally

1. Set `JAVA_HOME` to JDK 25. The project includes the Maven wrapper.
2. [Download Camunda 8 Run 8.10](https://downloads.camunda.cloud/release/camunda/c8run/8.10/)
   for your platform and follow the [installation and startup guide](https://docs.camunda.io/docs/self-managed/quickstart/developer-quickstart/c8run/install-start/).
3. [Download Camunda Desktop Modeler](https://github.com/camunda/camunda-modeler/releases)
   for your platform to deploy the included process and form.
4. From the project root, run `./mvnw spring-boot:run` on macOS or Linux,
   or `.\mvnw.cmd spring-boot:run` on Windows.

The worker connects without authentication to `http://localhost:26500` (gRPC)
and `http://localhost:8080` (REST). To change these settings, edit
[application.yaml](src/main/resources/application.yaml).

## Try a scenario

1. In Camunda Desktop Modeler, deploy the [BPMN process](src/main/resources/error-manager-process.bpmn)
   and its [form](src/main/resources/error-manager.form) to your local cluster.
2. Start a new `errorManagerProcess` instance for each scenario.
3. In [Tasklist](http://localhost:8080/tasklist), open `ValuesReceiverHumanTask`,
   enter the scenario's `number_value` in **Insert Number**, and complete the task.
4. Check the process path, variables, and incidents in [Operate](http://localhost:8080/operate).
   If the boundary event catches the error, complete `HandleBusinessError` in
   Tasklist to finish the process.

## Test scenarios

| ID | `number_value` | Scenario | Expected result |
| --- | --- | --- | --- |
| CT01 | `1` | Normal execution | ✅ The process completes with `validationStatus: "SUCCESS"` and `valid: true`. |
| CT02 | `2` | Known BPMN error | 🟠 The boundary event catches `INVALID_NUMBER` and routes to `HandleBusinessError`. |
| CT03 | `3` | `RuntimeException` | 🔴 The job retries until it runs out of retries and creates an incident. |
| CT04 | `4` | Fail job with zero retries | 🔴 An incident occurs immediately. |
| CT05 | `5` | Unknown BPMN error | 🔴 The uncaught `UNKNOWN_ERROR` creates an incident. |
| CT06 | `6` | Retry with backoff | 🟡 The job becomes available again after 30 seconds if retries remain. |
| CT07 | `7` | Temporary failure with recovery | ✅ The job succeeds on retry. |
| CT08 | `8` | Job timeout | 🟡 The job becomes available again after the timeout. |
| CT09 | `9` | BPMN error with variables | 🟠 The boundary event catches the error and receives its payload. |
| CT10 | `10` | Technical failure converted to a BPMN error | 🟠 The boundary event catches the converted error. |

### Current worker behavior

- **CT03** uses an explicit fail job command to reduce retries by one per attempt.
  The worker does not throw a `RuntimeException`.
- **CT07–CT10** are planned. Inputs `7` through `10` currently follow the same
  `INVALID_NUMBER` path as CT02, as do other unrecognized integers.
- A missing or `null` value triggers `INVALID_NUMBER` with the message `Number is required`.

## Automated tests

Run `./mvnw test` with JDK 25. The suite checks that the Spring context loads
and uses a mocked Camunda client to verify the worker's commands. Use the
manual steps above to check process routing, retry timing, and incidents.

## Error Handling Lab

Follow the [lab guide](src/main/resources/README.md) to deploy the process
and forms and practice BPMN error handling and FEEL in Camunda 8.10. The lab
runs without the Spring Boot worker.
