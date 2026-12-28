package com.webmail.controller;

import javax.servlet.http.HttpSession;
import javax.websocket.HandshakeResponse;
import javax.websocket.server.HandshakeRequest;
import javax.websocket.server.ServerEndpointConfig;

public class WebSocketConfigurator extends ServerEndpointConfig.Configurator {
    public static final String USER_ID_KEY = "userId";

    @Override
    public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request, HandshakeResponse response) {
        HttpSession httpSession = (HttpSession) request.getHttpSession();
        if (httpSession != null) {
            Object userIdObj = httpSession.getAttribute(USER_ID_KEY);
            if (userIdObj instanceof Integer) {
                sec.getUserProperties().put(USER_ID_KEY, userIdObj);
            }
        }
    }
}
