package com.dilos.gpa.errormanager.workers;

import io.camunda.client.api.command.CompleteJobCommandStep1;
import io.camunda.client.api.command.FailJobCommandStep1;
import io.camunda.client.api.command.FailJobCommandStep1.FailJobCommandStep2;
import io.camunda.client.api.command.ThrowErrorCommandStep1;
import io.camunda.client.api.command.ThrowErrorCommandStep1.ThrowErrorCommandStep2;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidateVariablesWorkerTest {

    private static final long JOB_KEY = 42L;
    private final ValidateVariablesWorker worker = new ValidateVariablesWorker();

    @Mock
    private JobClient client;
    @Mock
    private ActivatedJob job;

    @BeforeEach
    void setUp() {
        when(job.getKey()).thenReturn(JOB_KEY);
    }

    @Test
    void completesJobWithSuccessVariables() {
        var command = mock(CompleteJobCommandStep1.class, RETURNS_SELF);
        when(client.newCompleteCommand(JOB_KEY)).thenReturn(command);
        when(command.send()).thenReturn(mock());

        worker.execute(client, job, 1);

        verify(command).variables(Map.of("validationStatus", "SUCCESS", "valid", true));
        verify(command).send();
    }

    @ParameterizedTest
    @CsvSource({
            " , INVALID_NUMBER, Number is required",
            "2, INVALID_NUMBER, The provided number is invalid",
            "99, INVALID_NUMBER, The provided number is invalid",
            "5, UNKNOWN_ERROR, Unhandled BPMN error"
    })
    void throwsBpmnError(Integer number, String code, String message) {
        var command = mock(ThrowErrorCommandStep1.class);
        var error = mock(ThrowErrorCommandStep2.class, RETURNS_SELF);
        when(client.newThrowErrorCommand(JOB_KEY)).thenReturn(command);
        when(command.errorCode(code)).thenReturn(error);
        when(error.send()).thenReturn(mock());

        worker.execute(client, job, number);

        verify(error).errorMessage(message);
        verify(error).send();
    }

    @ParameterizedTest
    @CsvSource({"3, 2", "1, 0", "0, 0"})
    void decrementsRetriesWithoutBackoff(int retries, int remaining) {
        var failure = expectFailure(retries, remaining);

        worker.execute(client, job, 3);

        verify(failure).errorMessage("Simulated technical failure");
        verify(failure, never()).retryBackoff(any());
        verify(failure).send();
    }

    @Test
    void setsRetriesToZeroImmediatelyForCriticalFailure() {
        var failure = expectFailure(3, 0);

        worker.execute(client, job, 4);

        verify(failure).errorMessage("Critical technical error");
        verify(failure, never()).retryBackoff(any());
        verify(failure).send();
    }

    @ParameterizedTest
    @CsvSource({"3, 2", "1, 0", "0, 0"})
    void decrementsRetriesWithThirtySecondBackoff(int retries, int remaining) {
        var failure = expectFailure(retries, remaining);

        worker.execute(client, job, 6);

        verify(failure).retryBackoff(Duration.ofSeconds(30));
        verify(failure).errorMessage("External service unavailable");
        verify(failure).send();
    }

    private FailJobCommandStep2 expectFailure(int retries, int remaining) {
        var command = mock(FailJobCommandStep1.class);
        var failure = mock(FailJobCommandStep2.class, RETURNS_SELF);
        when(job.getRetries()).thenReturn(retries);
        when(client.newFailCommand(JOB_KEY)).thenReturn(command);
        when(command.retries(remaining)).thenReturn(failure);
        when(failure.send()).thenReturn(mock());
        return failure;
    }
}
