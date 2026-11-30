package com.cloudsec.monitor.detection;

import com.cloudsec.monitor.event.SecurityEvent;
import jakarta.persistence.*;

@Entity
@Table(name = "alert_evidence", uniqueConstraints = {
        @UniqueConstraint(name = "uq_alert_event", columnNames = {"alert_id", "event_id"})
})
public class AlertEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alert_id", nullable = false)
    private Alert alert;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "event_id", nullable = false)
    private SecurityEvent event;

    @Column(name = "step_order", nullable = false)
    private int stepOrder = 1;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String rationale;

    public AlertEvidence() {
    }

    public AlertEvidence(Alert alert, SecurityEvent event, int stepOrder, String rationale) {
        this.alert = alert;
        this.event = event;
        this.stepOrder = stepOrder;
        this.rationale = rationale;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Alert getAlert() {
        return alert;
    }

    public void setAlert(Alert alert) {
        this.alert = alert;
    }

    public SecurityEvent getEvent() {
        return event;
    }

    public void setEvent(SecurityEvent event) {
        this.event = event;
    }

    public int getStepOrder() {
        return stepOrder;
    }

    public void setStepOrder(int stepOrder) {
        this.stepOrder = stepOrder;
    }

    public String getRationale() {
        return rationale;
    }

    public void setRationale(String rationale) {
        this.rationale = rationale;
    }
}
