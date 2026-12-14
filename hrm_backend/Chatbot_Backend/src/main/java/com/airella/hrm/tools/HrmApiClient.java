package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;

public interface HrmApiClient {
    JsonNode get(Service service, String path, UserContext user);
    JsonNode post(Service service, String path, Object body, UserContext user);
    JsonNode put(Service service, String path, Object body, UserContext user);
    JsonNode patch(Service service, String path, Object body, UserContext user);
}