package dev.commercepath.spring.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

// region request
/** The body of POST /orders. The annotations are checked before the controller method runs. */
public record OrderRequest(
        @NotBlank @Size(max = 40) String customerId,
        @NotEmpty @Size(max = 20) List<@NotNull @Valid Line> lines) {

    public record Line(
            @NotBlank @Pattern(regexp = "[A-Z]{2,5}-[0-9]{1,4}", message = "must look like RUN-9") String sku,
            @NotNull @Min(1) @Max(10) Integer quantity) {}   // Integer, so a missing value reaches validation
}
// endregion request
