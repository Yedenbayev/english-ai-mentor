package kz.mentor.englishaimentor.cli;

import org.springframework.stereotype.Component;

@Component
public class CliState {
    private Long activeSessionId;

    public Long getActiveSessionId() {
        return activeSessionId;
    }

    public void setActiveSessionId(Long activeSessionId) {
        this.activeSessionId = activeSessionId;
    }
}
