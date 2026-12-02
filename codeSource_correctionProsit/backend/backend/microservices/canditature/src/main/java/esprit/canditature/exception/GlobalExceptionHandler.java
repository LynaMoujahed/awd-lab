package esprit.canditature.exception;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // ---------- erreurs métier locales ----------

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequest(BadRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
    }

    // ---------- erreurs de communication distante (Feign) ----------

    /** Candidat ou job introuvable chez le fournisseur. */
    @ExceptionHandler(FeignException.NotFound.class)
    public ProblemDetail handleRemoteNotFound(FeignException.NotFound ex) {
        return problem(HttpStatus.NOT_FOUND, "Remote resource not found",
                "The requested candidate or job does not exist.");
    }

    /** Réponse JSON illisible pour le DTO. */
    @ExceptionHandler(DecodeException.class)
    public ProblemDetail handleDecode(DecodeException ex) {
        return problem(HttpStatus.BAD_GATEWAY, "Bad Gateway",
                "The remote service returned a response that cannot be read.");
    }

    /** Service arrêté (connexion refusée, timeout). */
    @ExceptionHandler(RetryableException.class)
    public ProblemDetail handleRetryable(RetryableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
                "A required service is not reachable. Try again later.");
    }

    /** Autres erreurs Feign, dont "Load balancer does not contain an instance" (service absent d'Eureka). */
    @ExceptionHandler(FeignException.class)
    public ProblemDetail handleFeign(FeignException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable",
                "A required service is not available in Eureka or failed to answer.");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }
}