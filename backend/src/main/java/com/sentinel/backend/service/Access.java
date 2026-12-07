package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.InvestigationCase;
import com.sentinel.backend.domain.Role;

/** Who may see or change which case. */
final class Access {
    private Access() {}

    static boolean canView(AuthUser me, InvestigationCase c) {
        return switch (me.role()) {
            case HEAD, ADMIN -> true;
            case SUPERVISOR -> c.station != null && c.station.id.equals(me.stationId());
            case OFFICER -> c.assignedOfficer != null && c.assignedOfficer.id.equals(me.id());
            default -> false;
        };
    }

    static void requireView(AuthUser me, InvestigationCase c) {
        if (!canView(me, c)) throw ApiException.forbidden("This case belongs to another station or officer");
    }

    static void requireManage(AuthUser me, InvestigationCase c) {
        boolean ok = me.is(Role.HEAD) || me.is(Role.ADMIN)
                || (me.is(Role.SUPERVISOR) && c.station != null && c.station.id.equals(me.stationId()));
        if (!ok) throw ApiException.forbidden("Only the station supervisor or the department head can do this");
    }
}
