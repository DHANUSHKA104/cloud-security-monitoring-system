package com.cloudsec.monitor.report;

import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.incident.Incident;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.security.UserPrincipal;
import com.cloudsec.monitor.team.TeamMemberRepository;
import com.cloudsec.monitor.user.Role;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;
    private final IncidentRepository incidentRepository;
    private final TeamMemberRepository teamMemberRepository;

    public ReportController(
            ReportService reportService,
            IncidentRepository incidentRepository,
            TeamMemberRepository teamMemberRepository
    ) {
        this.reportService = reportService;
        this.incidentRepository = incidentRepository;
        this.teamMemberRepository = teamMemberRepository;
    }

    private Incident authorizeIncidentReportAccess(UUID incidentId, UserPrincipal principal) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Incident not found with ID: " + incidentId));

        if (principal == null || principal.getRole() == Role.VIEWER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Viewers are not permitted to export incident dossiers");
        }

        if (principal.getRole() == Role.ADMIN) {
            return incident;
        }

        // Analyst object-level check (prevent IDOR across unrelated incidents)
        boolean isAssignee = incident.getAssignee() != null && incident.getAssignee().getId().equals(principal.getId());
        boolean isCreator = incident.getCreatedBy() != null && incident.getCreatedBy().getId().equals(principal.getId());
        boolean isTeamMember = incident.getTeam() != null
                && teamMemberRepository.findByTeamIdAndUserId(incident.getTeam().getId(), principal.getId()).isPresent();

        if (!isAssignee && !isCreator && !isTeamMember) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Analysts may only export reports for incidents assigned to them or their team");
        }
        return incident;
    }

    @GetMapping("/incident/{id}/pdf")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
    public ResponseEntity<byte[]> downloadIncidentPdf(
            @PathVariable("id") UUID incidentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Incident incident = authorizeIncidentReportAccess(incidentId, principal);
        byte[] pdfBytes = reportService.generateIncidentPdf(incidentId);
        String filename = "incident-" + incident.getCode() + "-dossier.pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/incident/{id}/csv")
    @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
    public ResponseEntity<byte[]> downloadIncidentCsv(
            @PathVariable("id") UUID incidentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Incident incident = authorizeIncidentReportAccess(incidentId, principal);
        byte[] csvBytes = reportService.generateIncidentCsv(incidentId);
        String filename = "incident-" + incident.getCode() + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .body(csvBytes);
    }
}
