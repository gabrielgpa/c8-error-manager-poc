package com.dilos.gpa.errormanager.workers;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
public class ValidateVariablesWorker {

    @JobWorker(
            type = "validate-variables",
            autoComplete = false
    )
    public void execute(
            JobClient client,
            ActivatedJob job,
            @Variable(name = "number_value") Integer number) {

        log.info("Number: {}", number);
        log.info("Job Key: {}", job.getKey());
        log.info("Retries: {}", job.getRetries());

        if (number == null) {
            client.newThrowErrorCommand(job.getKey())
                    .errorCode("INVALID_NUMBER")
                    .errorMessage("Number is required")
                    .send()
                    .join();
            return;
        }

        switch (number) {

            case 1 -> completeJob(client, job);

            case 2 -> throwBusinessError(client, job);

            case 3 -> failJob(client, job);

            case 4 -> createIncident(client, job);

            case 5 -> throwUnhandledError(client, job);

            case 6 -> retryWithBackoff(client, job);

            default -> throwBusinessError(client, job);
        }
    }

    private void completeJob(JobClient client, ActivatedJob job) {

        client.newCompleteCommand(job.getKey())
                .variables(Map.of(
                        "validationStatus", "SUCCESS",
                        "valid", true
                ))
                .send()
                .join();
    }

    private void throwBusinessError(
            JobClient client, ActivatedJob job) {

        client.newThrowErrorCommand(job.getKey())
                .errorCode("INVALID_NUMBER")
                .errorMessage("The provided number is invalid")
                .send()
                .join();
    }

    private void failJob(JobClient client, ActivatedJob job) {

        client.newFailCommand(job.getKey())
                .retries(Math.max(0, job.getRetries() - 1))
                .errorMessage("Simulated technical failure")
                .send()
                .join();
    }

    private void createIncident(
            JobClient client, ActivatedJob job) {

        client.newFailCommand(job.getKey())
                .retries(0)
                .errorMessage("Critical technical error")
                .send()
                .join();
    }

    private void throwUnhandledError(
            JobClient client, ActivatedJob job) {

        client.newThrowErrorCommand(job.getKey())
                .errorCode("UNKNOWN_ERROR")
                .errorMessage("Unhandled BPMN error")
                .send()
                .join();
    }

    private void retryWithBackoff(
            JobClient client, ActivatedJob job) {

        client.newFailCommand(job.getKey())
                .retries(Math.max(0, job.getRetries() - 1))
                .retryBackoff(Duration.ofSeconds(30))
                .errorMessage("External service unavailable")
                .send()
                .join();
    }
}

