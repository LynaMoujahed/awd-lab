package esprit.canditature.service;

import esprit.canditature.dto.*;
import esprit.canditature.entity.Application;
import esprit.canditature.exception.BadRequestException;
import esprit.canditature.exception.ConflictException;
import esprit.canditature.exception.ResourceNotFoundException;
import esprit.canditature.feignClient.CandidatClient;
import esprit.canditature.feignClient.JobClient;
import esprit.canditature.repository.ApplicationRepository;
import feign.FeignException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class ApplicationService {

    private final ApplicationRepository repository;
    private final CandidatClient candidatClient;
    private final JobClient jobClient;

    public ApplicationService(ApplicationRepository repository,
                              CandidatClient candidatClient,
                              JobClient jobClient) {
        this.repository = repository;
        this.candidatClient = candidatClient;
        this.jobClient = jobClient;
    }

    // ---------- lecture ----------

    public List<Application> search(Long candidateId, Long jobId) {
        if (candidateId != null && jobId != null) {
            return repository.findByCandidateIdAndJobId(candidateId, jobId);
        }
        if (candidateId != null) {
            return repository.findByCandidateId(candidateId);
        }
        if (jobId != null) {
            return repository.findByJobId(jobId);
        }
        return repository.findAll();
    }

    /** Une candidature enrichie avec le candidat et le job (2 appels Feign). */
    public CandidatureResponse findById(Long id) {
        Application application = getOrThrow(id);
        Candidate candidate = fetchCandidate(application.getCandidateId());
        JobResponse job = fetchJob(application.getJobId());
        return toResponse(application, candidate, job);
    }

    // ---------- création : règles 1 à 5 ----------

    public CandidatureResponse create(CandidatureRequest request) {
        if (request.candidateId() == null || request.jobId() == null) {
            throw new BadRequestException("candidateId and jobId are required.");
        }
        if (request.motivation() == null || request.motivation().isBlank()) {
            throw new BadRequestException("motivation is required.");
        }

        // Règle 5 : la date ne peut pas être dans le futur (400)
        LocalDate date = request.applicationDate() != null ? request.applicationDate() : LocalDate.now();
        checkNotInFuture(date);

        // Règle 1 : le candidat doit exister (404)
        Candidate candidate = fetchCandidate(request.candidateId());

        // Règle 2 : le job doit exister (404)
        JobResponse job = fetchJob(request.jobId());

        // Règle 3 : le job doit être disponible (409)
        if (!Boolean.TRUE.equals(job.available())) {
            throw new ConflictException("Job " + job.id() + " is not available.");
        }

        // Règle 4 : une seule candidature par couple (candidat, job) (409)
        if (repository.existsByCandidateIdAndJobId(request.candidateId(), request.jobId())) {
            throw new ConflictException("Candidate " + request.candidateId()
                    + " already applied to job " + request.jobId() + ".");
        }

        Application saved;
        try {
            saved = repository.save(new Application(
                    request.candidateId(), request.jobId(), request.motivation().trim(), date));
        } catch (DataIntegrityViolationException e) {
            // filet de sécurité : la contrainte d'unicité en base a refusé un doublon simultané
            throw new ConflictException("Candidate " + request.candidateId()
                    + " already applied to job " + request.jobId() + ".");
        }
        return toResponse(saved, candidate, job);
    }

    // ---------- modification / suppression ----------

    public Application update(Long id, CandidatureUpdateRequest request) {
        Application application = getOrThrow(id);

        if (request.motivation() != null) {
            if (request.motivation().isBlank()) {
                throw new BadRequestException("motivation cannot be blank.");
            }
            application.setMotivation(request.motivation().trim());
        }
        if (request.applicationDate() != null) {
            checkNotInFuture(request.applicationDate());
            application.setApplicationDate(request.applicationDate());
        }
        return repository.save(application);
    }

    public void delete(Long id) {
        repository.delete(getOrThrow(id));
    }

    // ---------- utilitaires ----------

    private Application getOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Application " + id + " not found."));
    }

    private void checkNotInFuture(LocalDate date) {
        if (date.isAfter(LocalDate.now())) {
            throw new BadRequestException("applicationDate cannot be in the future.");
        }
    }

    private Candidate fetchCandidate(Long id) {
        try {
            return candidatClient.findById(id);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Candidate " + id + " not found.");
        }
    }

    private JobResponse fetchJob(Long id) {
        try {
            return jobClient.findById(id);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Job " + id + " not found.");
        }
    }

    private CandidatureResponse toResponse(Application a, Candidate candidate, JobResponse job) {
        return new CandidatureResponse(a.getId(), a.getMotivation(), a.getApplicationDate(), candidate, job);
    }
}