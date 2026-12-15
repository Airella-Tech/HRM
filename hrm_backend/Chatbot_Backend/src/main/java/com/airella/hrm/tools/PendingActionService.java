
package com.airella.hrm.tools;

import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.entity.PendingActionStatus;
import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

@org.springframework.stereotype.Service
public class PendingActionService {

    private final PendingActionRepository repository;
    private final ObjectMapper objectMapper;
    private final HrmApiClient hrmApiClient;

    public PendingActionService(
            PendingActionRepository repository,
            ObjectMapper objectMapper,
            HrmApiClient hrmApiClient
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.hrmApiClient = hrmApiClient;
    }

    /**
     * Save an action that requires explicit user confirmation.
     */
    @Transactional
    public PendingAction createPendingAction(
            UserContext user,
            String activeArea,
            String actionType,
            Object payload,
            String summary
    ) {
        if (user == null || user.userId() == null) {
            throw new IllegalArgumentException(
                    "Authenticated user is required."
            );
        }

        if (activeArea == null
                || !activeArea.equalsIgnoreCase("RECRUITER")) {
            throw new IllegalArgumentException(
                    "Pending actions are only allowed in the Recruitment area."
            );
        }

        if (actionType == null || actionType.isBlank()
                || payload == null
                || summary == null || summary.isBlank()) {
            throw new IllegalArgumentException(
                    "Pending action details are incomplete."
            );
        }

        PendingAction action = new PendingAction();
        action.setUserId(user.userId());
        action.setActiveArea("RECRUITER");
        action.setUserRole(user.role());
        action.setActionType(actionType);
        action.setPayloadJson(serializePayload(payload));
        action.setSummary(summary);
        action.setStatus(PendingActionStatus.PENDING);
        action.setExpiresAt(
                Instant.now().plus(10, ChronoUnit.MINUTES)
        );

        return repository.save(action);
    }

    /**
     * Confirm a pending action using only its server-stored payload.
     */
    @Transactional
    public JsonNode confirmPendingAction(
            UUID actionId,
            UserContext user,
            String activeArea
    ) {
        if (actionId == null || user == null || user.userId() == null) {
            throw new IllegalArgumentException(
                    "Pending action and authenticated user are required."
            );
        }

        if (activeArea == null
                || !activeArea.equalsIgnoreCase("RECRUITER")) {
            throw new IllegalArgumentException(
                    "This action is only allowed in the Recruitment area."
            );
        }

        PendingAction action = repository.findOwnedActionForUpdate(
                actionId,
                user.userId(),
                "RECRUITER"
        ).orElseThrow(() -> new IllegalArgumentException(
                "Pending action was not found or you do not have access to it."
        ));

        if (action.getStatus() != PendingActionStatus.PENDING) {
            throw new IllegalStateException(
                    "This action has already been processed or is no longer available."
            );
        }

        if (action.getExpiresAt() == null
                || !Instant.now().isBefore(action.getExpiresAt())) {
            action.setStatus(PendingActionStatus.EXPIRED);
            return null;
        }

        JsonNode payload;

        try {
            payload = objectMapper.readTree(action.getPayloadJson());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Could not read the saved action details.",
                    ex
            );
        }

        JsonNode response;

        switch (action.getActionType()) {

            case "CREATE_VACANCY":
                response = hrmApiClient.post(
                        Service.RECRUITMENT,
                        "/api/recruitment/jobs",
                        payload,
                        user
                );
                break;

            case "SCHEDULE_INTERVIEW":
                response = hrmApiClient.post(
                        Service.RECRUITMENT,
                        "/api/recruitment/interviews",
                        payload,
                        user
                );
                break;

            case "ASSIGN_INTERVIEW_TEMPLATE":

                JsonNode vacancyIdNode = payload.get("vacancyId");
                JsonNode templateIdNode = payload.get("templateId");

                if (vacancyIdNode == null
                        || !vacancyIdNode.canConvertToLong()
                        || vacancyIdNode.asLong() <= 0
                        || templateIdNode == null
                        || !templateIdNode.canConvertToLong()
                        || templateIdNode.asLong() <= 0) {
                    throw new IllegalStateException(
                            "Saved vacancy or interview template ID is invalid."
                    );
                }

                Long vacancyId = vacancyIdNode.asLong();

                response = hrmApiClient.put(
                        Service.RECRUITMENT,
                        "/api/recruitment/interview-templates/vacancies/"
                                + vacancyId + "/assign",
                        Map.of("templateId", templateIdNode.asLong()),
                        user
                );
                break;

            case "CANCEL_INTERVIEW":

                JsonNode interviewIdNode = payload.get("interviewId");

                if (interviewIdNode == null
                        || !interviewIdNode.canConvertToLong()
                        || interviewIdNode.asLong() <= 0) {
                    throw new IllegalStateException(
                            "Saved interview ID is invalid."
                    );
                }

                response = hrmApiClient.patch(
                        Service.RECRUITMENT,
                        "/api/recruitment/interviews/"
                                + interviewIdNode.asLong() + "/status",
                        Map.of("status", "Cancelled"),
                        user
                );
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported pending action type."
                );
        }

        // Mark confirmed only after the Recruitment API succeeds.
        action.setStatus(PendingActionStatus.CONFIRMED);

        return response;
    }

    /**
     * Cancel a pending action.
     */
    @Transactional
    public boolean cancelPendingAction(
            UUID actionId,
            UserContext user,
            String activeArea
    ) {
        if (actionId == null || user == null || user.userId() == null
                || activeArea == null
                || !activeArea.equalsIgnoreCase("RECRUITER")) {
            return false;
        }

        PendingAction action = repository.findOwnedActionForUpdate(
                actionId,
                user.userId(),
                "RECRUITER"
        ).orElse(null);

        if (action == null
                || action.getStatus() != PendingActionStatus.PENDING) {
            return false;
        }

        if (!Instant.now().isBefore(action.getExpiresAt())) {
            action.setStatus(PendingActionStatus.EXPIRED);
            return false;
        }

        action.setStatus(PendingActionStatus.CANCELLED);
        return true;
    }

    private String serializePayload(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Could not save the pending action details.",
                    ex
            );
        }
    }
}
