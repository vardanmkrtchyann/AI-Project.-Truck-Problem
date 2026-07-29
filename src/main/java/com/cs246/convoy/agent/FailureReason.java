package com.cs246.convoy.agent;

/** Why a mission ended without filling the tank. */
public enum FailureReason {
    NONE,
    NO_INITIAL_PLAN,
    NO_PLAN_AFTER_OUTAGE
}
