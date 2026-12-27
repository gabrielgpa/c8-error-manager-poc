# Error handling in Camunda 8.10

To predict the outcome of a process instance, find the throwing event, trace its enclosing scopes, and identify which activities the catch event interrupts. Then check which variables remain available.

## Throwing, catching, and propagating errors

An **Error End Event** ends a path by throwing a BPMN error. The global error definition has an XML ID and an error code. For example, `ThrowInvalid` references the definition named **Invalid Number**. The engine looks for a handler matching the code `INVALID_NUMBER`. Changing the display name alone leaves that match intact.

An **Error Boundary Event** attaches to an activity. When it catches an error, it interrupts the activity, cancels active work inside it, and follows the outgoing boundary flow. For input 2, the instance leaves `ValidateVariablesTask`, records the error, and waits for a correction. Completing `CorrectInvalidNumber` starts a new execution of the validation subprocess.

During **error propagation**, the engine searches for a matching handler from the innermost scope outward. A **catch-all** omits `errorRef`. Within one scope, a matching code takes priority over a catch-all. An inner catch-all can handle an error before it reaches a specific handler in an outer scope. Camunda allows only one catch-all and one handler per specific code in a given scope.

| Input | Throwing event and code | Handler location | Next user task |
|---|---|---|---|
| 2 | ThrowInvalid · INVALID_NUMBER | CatchInvalid on ValidateVariablesTask | CorrectInvalidNumber |
| 3 | ThrowBlocked · BLOCKED_NUMBER | CatchBlocked on ValidateVariablesTask | ManualReview |
| 4 | ThrowUnexpected · UNEXPECTED_ERROR | CatchAll on GenericScope only | HandleBusinessError |
| 5 | ThrowLimit · MAX_ATTEMPTS_EXCEEDED | CatchLimit on ValidateVariablesTask | ManualReview |
| 6 | ThrowGlobal · GLOBAL_VALIDATION_ERROR | CatchGlobal in the process-level event subprocess | GlobalErrorTreatment |
| 9 | ThrowUnhandled · UNHANDLED_ERROR | None | Incident at ThrowUnhandled |

The **Error Event Subprocess** `GlobalErrorHandler` sits at process scope. It has no incoming or outgoing sequence flows. Its interrupting start event listens only for `GLOBAL_VALIDATION_ERROR`. When it fires, it interrupts the main flow. After the user acknowledges the error, `GlobalEnd` ends the handler and the instance finishes without reaching `EndProcess`.

**Exam practice.** What would happen if you moved the catch-all to the boundary of `ValidateVariablesTask`? It would catch the errors in scenarios 6 and 9 before they reached process scope. In this model, only scenario 4 enters `GenericScope`. All other throwing events sit outside its boundary.

See the Camunda references for [error events](https://docs.camunda.io/docs/components/modeler/bpmn/error-events/) and [event subprocesses](https://docs.camunda.io/docs/components/modeler/bpmn/event-subprocesses/).

## Variable scope and FEEL

`InitializeVariables` produces a FEEL context in `result`. Output mappings copy each property to the root scope. The variable `number` starts as null until the user fills in the required numeric field. The initial control values are `attempts = 0`, `maxAttempts = 3`, `valid = false`, `validationStatus = "PENDING"`, `manualReviewRequired = false`, and `reminderSent = false`. All three diagnostic fields start as empty strings.

- **Variable propagation.** A task updating an existing variable writes to the nearest scope that defines it. No local input in `ValidateVariablesTask` shadows the counter. Each increment reaches the root scope before the next timer or error. Interrupting the subprocess would discard a local-only counter.
- **Diagnostics.** The handler script tasks explicitly write `errorCode`, `errorMessage`, and `errorSource` after the catch. The source identifies the throwing event. In T09, the script records the error before throwing it because there is no handler. The catch-all records the only code that can currently originate in `GenericScope`. If you add more throwing events to that scope, record each diagnostic before throwing the error.
- **New input.** The previous error stays visible during correction. When the user submits a new number, the task output mappings clear the diagnostic fields and restore `PENDING`. Scenarios 2, 4, and the default path require user action on each repetition.
- **Manual review.** The flag `manualReviewRequired` records whether the case required intervention. It stays true after a decision or timeout acknowledgment. Check the active task and status to determine whether review is still pending. Approval sets `valid = true`. Rejection leaves `valid = false`.
- **Shared form.** Tasks using `ErrorTreatment` define local inputs `taskMessage` and `showOptions`. The condition `= showOptions = false` hides the action choices on acknowledgment tasks. Only `HandleBusinessError` offers **Correct the number** and **Close the process**. Its output mapping converts the choice to `REINPUT` or `CLOSED`.

See [variable scopes and mappings](https://docs.camunda.io/docs/components/concepts/variables/) and [FEEL script tasks](https://docs.camunda.io/docs/components/modeler/bpmn/script-tasks/).

## Boundary events and timers

Error catch events in Camunda 8 are interrupting. Timer boundary events support both behaviors.

| Property | Interrupting boundary event in scenario 7 | Non-interrupting boundary event in scenario 8 |
|---|---|---|
| Duration | PT30S on WaitingApproval | PT15S on WaitingUserAction |
| Task finishes first | The engine cancels the timer | The engine cancels the timer |
| Timer fires first | The engine cancels the approval task and follows RecordTimeout | The engine starts an additional path and keeps the task active |
| Completion | TimeoutTreatment acknowledges the timeout and preserves TIMEOUT | SendReminder sets reminderSent to true and ReminderEnd ends only the reminder path |

The reminder uses a one-shot timer and sends no external messages. The **None End Event** at `ReminderEnd` lets the user task continue. A terminate end event in the validation scope would cancel the remaining work. See the [timer event reference](https://docs.camunda.io/docs/components/modeler/bpmn/timer-events/).

## Business retries, technical retries, and incidents

For input 5, `IncrementAttempts` evaluates `= attempts + 1`. The gateway checks `= attempts < maxAttempts`. At counts 1 and 2, the process waits for `PT10S` and returns to the number check at `Case5`. At 3, it proceeds immediately to `ThrowLimit`. The initial attempt counts toward the limit, so three attempts involve two waits totaling about 20 seconds.

| Mechanism | What controls it | Observable effect |
|---|---|---|
| Business retry | The BPMN model uses a counter, gateway, and timer | Reaching the limit triggers a caught error and a human decision |
| Technical retry | The job has a remaining retry count and an optional backoff | A failed job can run again while retries remain. Exhausting retries can create an incident |
| BPMN error | The engine matches the code against handlers in the enclosing scopes | A match changes the execution path. An uncaught error creates an incident |
| Technical failure | The component executing the operation | A FEEL evaluation failure can create an incident without activating an error boundary event |

An **incident** signals that execution needs intervention. A BPMN catch-all handles BPMN errors only. This lab uses built-in FEEL evaluation for automated tasks and `zeebe:userTask` for human tasks. It uses no worker retries.

**Why can't you fix scenario 9 by changing `number`?** The instance has already reached `ThrowUnhandled`. The `UNHANDLED_ERROR_EVENT` incident belongs to the Error End Event, and the deployed model for that instance lacks a matching handler. Resolving an incident cannot add a handler or reevaluate earlier gateways. Deploying a corrected version leaves existing instances unchanged. For this exercise, record the diagnostic, cancel the test instance, and start a new one. In production, assess completed work before restarting or compensating operations.

The [unhandled error documentation](https://docs.camunda.io/docs/components/modeler/bpmn/error-events/#unhandled-errors) explains how resolving an incident for an error thrown during job execution can make the job available again.
