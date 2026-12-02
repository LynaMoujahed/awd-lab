package esprit.canditature.dto;

import org.springframework.boot.autoconfigure.amqp.RabbitConnectionDetails;

/** JSON reçu de CANDIDAT : GET /mic1/candidates/{id}. */
public record Candidate(Long id, String firstname, String lastname, String email, RabbitConnectionDetails.Address address) {
}