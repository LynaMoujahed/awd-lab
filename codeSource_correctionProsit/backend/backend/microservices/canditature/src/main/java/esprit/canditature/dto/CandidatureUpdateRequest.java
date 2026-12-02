package esprit.canditature.dto;

import java.time.LocalDate;

/** Corps de PUT : les deux champs sont facultatifs, seuls ceux fournis sont modifiés. */
public record CandidatureUpdateRequest(String motivation, LocalDate applicationDate) {
}