package za.selvedge.households;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.households.HouseholdService.HouseholdView;
import za.selvedge.households.HouseholdService.MemberInput;

@RestController
@RequestMapping("/api/households")
public class HouseholdController {

    private final HouseholdService service;

    public HouseholdController(HouseholdService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<HouseholdView> list(@RequestParam(required = false) String q) {
        return service.list(q);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public HouseholdView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/by-client/{clientId}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public ResponseEntity<HouseholdView> forClient(@PathVariable UUID clientId) {
        return service.forClient(clientId).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('HOUSEHOLD_WRITE')")
    public HouseholdView create(@Valid @RequestBody HouseholdInput input) {
        return service.create(input.name(), input.members());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('HOUSEHOLD_WRITE')")
    public HouseholdView update(@PathVariable UUID id, @Valid @RequestBody HouseholdInput input) {
        return service.update(id, input.name(), input.members(), input.version());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('HOUSEHOLD_WRITE')")
    public void dissolve(@PathVariable UUID id) {
        service.dissolve(id);
    }

    public record HouseholdInput(@NotBlank @Size(max = 200) String name,
                                 @NotEmpty List<MemberInput> members,
                                 Long version) {
    }
}
