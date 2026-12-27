# Error Handling Lab

Practice BPMN error handling and FEEL in Camunda 8.10 as you prepare for the Camunda Certified Professional Developer exam. The number you enter in the first user task selects the scenario.

The executable process `ErrorHandlingLab` builds on the original `error-manager-process.bpmn`, which remains unchanged. In the lab, `ValidateVariablesTask` is an expanded embedded subprocess. You can run the lab without the project application, job workers, Connectors, or external services.

## Set up and deploy

1. Use Camunda Desktop Modeler with 8.10 support and a **test cluster** running Camunda 8.10 with Tasklist and Operate. You need permission to deploy resources, start instances, complete tasks, and inspect incidents. Scenario 9 deliberately creates an incident.
2. For a local Camunda 8 Run installation, run `./c8run start --disable-connectors` from the distribution directory. Check the startup output for connection details. The default local cluster endpoint is `http://localhost:8080`. Set Modeler authentication to **None** for this default local setup.
3. In Desktop Modeler, select **File → Open File** and open [ValuesReceiver](forms/ValuesReceiver.form), [ErrorTreatment](forms/ErrorTreatment.form), and [ManualReview](forms/ManualReview.form). In each tab, select the same connection, click the rocket icon, and choose **Deploy Form**.
4. Open [ErrorHandlingLab.bpmn](bpmn/ErrorHandlingLab.bpmn). Verify the Camunda 8.10 execution platform and choose **Deploy BPMN** using the same connection and tenant. Deploy only these four lab resources. The `latest` binding resolves each form ID to its latest version when the task becomes active. Avoid reusing these form IDs for other exercises in the same tenant.
5. Click the play button and choose **Start BPMN process instance**. Use `{}` for the initial variables. Record the instance key and start a fresh instance for each test.

## Run the scenarios

In [local Tasklist](http://localhost:8080/tasklist), open `ValuesReceiverHumanTask`, claim it if necessary, enter a number, and complete the task. Saving a draft leaves the task open. For timed scenarios, the clock starts when the engine activates the next task, even if you have yet to open it.

In [local Operate](http://localhost:8080/operate), find **Error Handling Lab** and the instance key you recorded. Follow the executed path, select the process instance scope to see its variables, and inspect any incidents. Allow time for the view to refresh after each action. For a remote cluster, use its Tasklist and Operate URLs.

| Number | What to do in Tasklist | What to check in Operate |
|---|---|---|
| 1 | Complete the input task. | `SUCCESS`, `valid = true`, and `EndProcess`. |
| 2 | Replace 2 with 1 in `CorrectInvalidNumber`. | `INVALID_NUMBER` appears before correction. The new value passes validation. |
| 3 | Approve or reject in `ManualReview`. | `BLOCKED_NUMBER` followed by `SUCCESS` or `REJECTED`. |
| 4 | In `HandleBusinessError`, choose **Correct the number** and enter 1 on the input form, or choose **Close the process**. | The local catch-all handles `UNEXPECTED_ERROR`. Closing sets the status to `CLOSED`. |
| 5 | Wait through two 10-second delays, then decide in `ManualReview`. | `attempts` reaches 3 and the process throws `MAX_ATTEMPTS_EXCEEDED`. |
| 6 | Complete `GlobalErrorTreatment`. | The event subprocess ends at `GlobalEnd` with `GLOBAL_HANDLED`. |
| 7 | Complete `WaitingApproval` within 30 seconds, or wait for cancellation and complete `TimeoutTreatment`. | `SUCCESS` or `TIMEOUT`. |
| 8 | Leave `WaitingUserAction` open for more than 15 seconds, then complete it. Repeat in a fresh instance and finish earlier. | `reminderSent` distinguishes the two cases. Both end with `SUCCESS`. |
| 9 | Complete the input task and inspect the incident. | `UNHANDLED_ERROR_EVENT` at `ThrowUnhandled`. After inspection, cancel only this test instance. |
| Other | Acknowledge `InvalidInput`, then enter 1 in the input task. | The default flow returns to the input form. |

## Study and verification

- [Test matrix and acceptance criteria](docs/TEST-SCENARIOS.md)
- [Error propagation, variable scopes, retries, and incidents](docs/ERROR-HANDLING.md)

See the [Desktop Modeler forms guide](https://docs.camunda.io/docs/components/modeler/desktop-modeler/utilize-forms/) for deployment steps and the [user task reference](https://docs.camunda.io/docs/components/modeler/bpmn/user-tasks/) for form IDs and version binding.
