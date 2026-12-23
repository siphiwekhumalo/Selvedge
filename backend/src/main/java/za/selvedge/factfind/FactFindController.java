package za.selvedge.factfind;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.factfind.FactFindService.DraftView;
import za.selvedge.factfind.FactFindService.VersionView;

@RestController
@RequestMapping("/api/clients/{clientId}/fact-find")
public class FactFindController {

    private final FactFindService service;

    public FactFindController(FactFindService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public ResponseEntity<DraftView> get(@PathVariable UUID clientId) {
        return service.get(clientId).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public DraftView start(@PathVariable UUID clientId) {
        return service.start(clientId);
    }

    @PutMapping
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public DraftView save(@PathVariable UUID clientId, @Valid @RequestBody SaveRequest request) {
        return service.save(clientId, request.data(), request.lockVersion());
    }

    @PostMapping("/complete")
    @PreAuthorize("hasAuthority('FACT_FIND_COMPLETE')")
    public DraftView complete(@PathVariable UUID clientId, @Valid @RequestBody CompleteRequest request) {
        return service.complete(clientId, request.note(), request.lockVersion());
    }

    @GetMapping("/versions/{versionNo}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public VersionView version(@PathVariable UUID clientId, @PathVariable int versionNo) {
        return service.version(clientId, versionNo);
    }

    public record SaveRequest(@NotNull @Valid FactFindData data, @NotNull Long lockVersion) {
    }

    public record CompleteRequest(@Size(max = 1000) String note, @NotNull Long lockVersion) {
    }
}
