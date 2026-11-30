package com.cloudsec.monitor.report;

import com.cloudsec.monitor.blocklist.IpBlocklist;
import com.cloudsec.monitor.blocklist.IpBlocklistRepository;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.detection.Alert;
import com.cloudsec.monitor.detection.AlertRepository;
import com.cloudsec.monitor.incident.Incident;
import com.cloudsec.monitor.incident.IncidentEvent;
import com.cloudsec.monitor.incident.IncidentEventRepository;
import com.cloudsec.monitor.incident.IncidentRepository;
import com.cloudsec.monitor.playbook.IncidentPlaybookExecution;
import com.cloudsec.monitor.playbook.IncidentPlaybookExecutionRepository;
import com.cloudsec.monitor.playbook.PlaybookStep;
import com.cloudsec.monitor.playbook.PlaybookStepRepository;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class ReportService {

    private final IncidentRepository incidentRepository;
    private final IncidentEventRepository eventRepository;
    private final AlertRepository alertRepository;
    private final PlaybookStepRepository stepRepository;
    private final IncidentPlaybookExecutionRepository executionRepository;
    private final IpBlocklistRepository blocklistRepository;

    public ReportService(
            IncidentRepository incidentRepository,
            IncidentEventRepository eventRepository,
            AlertRepository alertRepository,
            PlaybookStepRepository stepRepository,
            IncidentPlaybookExecutionRepository executionRepository,
            IpBlocklistRepository blocklistRepository
    ) {
        this.incidentRepository = incidentRepository;
        this.eventRepository = eventRepository;
        this.alertRepository = alertRepository;
        this.stepRepository = stepRepository;
        this.executionRepository = executionRepository;
        this.blocklistRepository = blocklistRepository;
    }

    private String sanitizeCsv(String input) {
        if (input == null) return "";
        String s = input.trim();
        if (!s.isEmpty() && (s.startsWith("=") || s.startsWith("+") || s.startsWith("-") || s.startsWith("@")
                || s.startsWith("\t") || s.startsWith("\r"))) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    /**
     * Normalizes Unicode text to WinAnsi-safe representation so unusual characters
     * never render blank in standard OpenPDF Helvetica fonts.
     */
    private String safePdfText(String input) {
        if (input == null) return "";
        String normalized = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFKD);
        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) {
                continue;
            }
            if ((c >= 0x20 && c <= 0x7E) || (c >= 0xA0 && c <= 0xFF) || c == '\n') {
                sb.append(c);
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public byte[] generateIncidentCsv(UUID incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Incident not found with ID: " + incidentId));

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Microsoft Excel
        sb.append("Incident Code,Title,Priority,Status,Category,Created At,SLA Due At,Assignee\n");
        sb.append(sanitizeCsv(incident.getCode())).append(",")
          .append(sanitizeCsv(incident.getTitle())).append(",")
          .append(sanitizeCsv(incident.getPriority().name())).append(",")
          .append(sanitizeCsv(incident.getStatus().name())).append(",")
          .append(sanitizeCsv(incident.getCategory())).append(",")
          .append(sanitizeCsv(incident.getCreatedAt().toString())).append(",")
          .append(sanitizeCsv(incident.getSlaDueAt() != null ? incident.getSlaDueAt().toString() : "N/A")).append(",")
          .append(sanitizeCsv(incident.getAssignee() != null ? incident.getAssignee().getFullName() : "Unassigned")).append("\n\n");

        sb.append("Timeline Events:\n");
        sb.append("Timestamp,Event Type,User,Details\n");
        List<IncidentEvent> events = eventRepository.findByIncidentIdOrderByCreatedAtAsc(incidentId);
        for (IncidentEvent ev : events) {
            sb.append(sanitizeCsv(ev.getCreatedAt().toString())).append(",")
              .append(sanitizeCsv(ev.getType())).append(",")
              .append(sanitizeCsv(ev.getActor() != null ? ev.getActor().getFullName() : "SYSTEM")).append(",")
              .append(sanitizeCsv(ev.getPayload())).append("\n");
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public byte[] generateIncidentPdf(UUID incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Incident not found with ID: " + incidentId));

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 40, 40);

        try {
            PdfWriter.getInstance(document, baos);
            document.open();

            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(15, 23, 42));
            Font subHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(51, 65, 85));
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(30, 41, 59));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);

            // Title Header Banner
            Paragraph banner = new Paragraph("SENTINELCORE ENTERPRISE SECURITY OPERATIONS", headerFont);
            banner.setAlignment(Element.ALIGN_CENTER);
            document.add(banner);

            Paragraph docType = new Paragraph("INCIDENT INVESTIGATION & RESPONSE DOSSIER", subHeaderFont);
            docType.setAlignment(Element.ALIGN_CENTER);
            docType.setSpacingAfter(15);
            document.add(docType);

            // Metadata Table
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setSpacingAfter(15);

            metaTable.addCell(createCell("Incident Code:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getCode(), bodyFont, Color.WHITE));

            metaTable.addCell(createCell("Title:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getTitle(), bodyFont, Color.WHITE));

            metaTable.addCell(createCell("Priority:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getPriority().name(), boldFont, Color.WHITE));

            metaTable.addCell(createCell("Status:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getStatus().name(), bodyFont, Color.WHITE));

            metaTable.addCell(createCell("Category:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getCategory(), bodyFont, Color.WHITE));

            metaTable.addCell(createCell("Assignee:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getAssignee() != null ? incident.getAssignee().getFullName() : "Admin (Default)", bodyFont, Color.WHITE));

            metaTable.addCell(createCell("Detected At:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getCreatedAt().toString(), bodyFont, Color.WHITE));

            metaTable.addCell(createCell("SLA Due At:", boldFont, Color.LIGHT_GRAY));
            metaTable.addCell(createCell(incident.getSlaDueAt() != null ? incident.getSlaDueAt().toString() : "N/A", bodyFont, Color.WHITE));

            document.add(metaTable);

            // Correlated SIEM Alerts
            List<Alert> alerts = alertRepository.findByIncidentIdOrderByLastSeenAtDesc(incidentId);
            if (!alerts.isEmpty()) {
                Paragraph alertsHeader = new Paragraph("Correlated SIEM Alerts", titleFont);
                alertsHeader.setSpacingBefore(10);
                alertsHeader.setSpacingAfter(6);
                document.add(alertsHeader);

                PdfPTable alertTable = new PdfPTable(4);
                alertTable.setWidthPercentage(100);
                alertTable.setWidths(new float[]{40, 20, 20, 20});
                alertTable.setSpacingAfter(15);

                alertTable.addCell(createCell("Alert Title", boldFont, Color.LIGHT_GRAY));
                alertTable.addCell(createCell("MITRE Technique", boldFont, Color.LIGHT_GRAY));
                alertTable.addCell(createCell("Severity", boldFont, Color.LIGHT_GRAY));
                alertTable.addCell(createCell("Telemetry Events", boldFont, Color.LIGHT_GRAY));

                for (Alert a : alerts) {
                    alertTable.addCell(createCell(a.getTitle(), bodyFont, Color.WHITE));
                    alertTable.addCell(createCell(a.getRule() != null ? a.getRule().getMitreTechnique() : "N/A", bodyFont, Color.WHITE));
                    alertTable.addCell(createCell(a.getSeverity(), bodyFont, Color.WHITE));
                    alertTable.addCell(createCell(String.valueOf(a.getEventCount()), bodyFont, Color.WHITE));
                }
                document.add(alertTable);
            }

            // Automated Playbook Execution Section
            List<IncidentPlaybookExecution> executions = executionRepository.findByIncidentId(incidentId);
            if (!executions.isEmpty()) {
                Paragraph pbHeader = new Paragraph("Automated Playbook Response Executions", titleFont);
                pbHeader.setSpacingBefore(10);
                pbHeader.setSpacingAfter(6);
                document.add(pbHeader);

                PdfPTable pbTable = new PdfPTable(3);
                pbTable.setWidthPercentage(100);
                pbTable.setWidths(new float[]{30, 20, 50});
                pbTable.setSpacingAfter(15);

                pbTable.addCell(createCell("Step Execution", boldFont, Color.LIGHT_GRAY));
                pbTable.addCell(createCell("Status", boldFont, Color.LIGHT_GRAY));
                pbTable.addCell(createCell("Action & Audit Details", boldFont, Color.LIGHT_GRAY));

                for (IncidentPlaybookExecution exec : executions) {
                    pbTable.addCell(createCell("Step ID: " + exec.getStepId().toString().substring(0, 8), bodyFont, Color.WHITE));
                    pbTable.addCell(createCell(exec.getStatus(), boldFont, Color.WHITE));
                    pbTable.addCell(createCell(exec.getNotes() != null ? exec.getNotes() : "Execution completed", bodyFont, Color.WHITE));
                }
                document.add(pbTable);
            }

            // Active Quarantined IP Audit Section
            List<IpBlocklist> blocklist = blocklistRepository.findByExpiresAtAfterOrderByBlockedAtDesc(Instant.now());
            if (!blocklist.isEmpty()) {
                Paragraph blHeader = new Paragraph("Application-Layer Containment (IP Blocklist Audit)", titleFont);
                blHeader.setSpacingBefore(10);
                blHeader.setSpacingAfter(6);
                document.add(blHeader);

                PdfPTable blTable = new PdfPTable(3);
                blTable.setWidthPercentage(100);
                blTable.setWidths(new float[]{30, 35, 35});
                blTable.setSpacingAfter(15);

                blTable.addCell(createCell("Quarantined IP Address", boldFont, Color.LIGHT_GRAY));
                blTable.addCell(createCell("Blocked By", boldFont, Color.LIGHT_GRAY));
                blTable.addCell(createCell("Quarantine Reason", boldFont, Color.LIGHT_GRAY));

                for (IpBlocklist b : blocklist) {
                    blTable.addCell(createCell(b.getIpAddress(), boldFont, Color.WHITE));
                    blTable.addCell(createCell(b.getBlockedByPlaybook(), bodyFont, Color.WHITE));
                    blTable.addCell(createCell(b.getReason(), bodyFont, Color.WHITE));
                }
                document.add(blTable);
            }

            // Footer Notice
            Paragraph footer = new Paragraph(
                    "Generated automatically by SentinelCore Enterprise Security Operations Platform on " +
                    DateTimeFormatter.ISO_INSTANT.format(Instant.now()) +
                    ". Prototype detection engine with live application-layer quarantine.",
                    FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY)
            );
            footer.setSpacingBefore(20);
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            document.close();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PDF incident report", e);
        }

        return baos.toByteArray();
    }

    private PdfPCell createCell(String text, Font font, Color bgColor) {
        PdfPCell cell = new PdfPCell(new Phrase(safePdfText(text), font));
        cell.setBackgroundColor(bgColor);
        cell.setPadding(6);
        return cell;
    }
}
