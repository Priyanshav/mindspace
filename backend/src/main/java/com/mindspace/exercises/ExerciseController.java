package com.mindspace.exercises;

import com.mindspace.exercises.dto.CompleteExerciseRequest;
import com.mindspace.exercises.dto.ExerciseCompletionResponse;
import com.mindspace.exercises.dto.ExerciseResponse;
import com.mindspace.exercises.dto.StreakResponse;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The exercise library and the exercise streak. */
@RestController
@RequestMapping("/api/exercises")
@Tag(name = "Exercises")
public class ExerciseController {

    private final ExerciseService exerciseService;

    public ExerciseController(ExerciseService exerciseService) {
        this.exerciseService = exerciseService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.EXERCISE_READ + "')")
    @Operation(summary = "The exercise library",
            description = "Optionally filtered by kind: BREATHING, CBT_WORKSHEET, "
                    + "JOURNAL_PROMPT, GUIDED_MEDITATION or GROUNDING.")
    public ResponseEntity<List<ExerciseResponse>> library(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(required = false) String kind) {
        return ResponseEntity.ok(exerciseService.library(kind, caller.id()));
    }

    @GetMapping("/{slug}")
    @PreAuthorize("hasAuthority('" + Permissions.EXERCISE_READ + "')")
    @Operation(summary = "One exercise, by slug")
    public ResponseEntity<ExerciseResponse> one(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable String slug) {
        return ResponseEntity.ok(exerciseService.bySlug(slug, caller.id()));
    }

    @PostMapping("/{exerciseId}/complete")
    @PreAuthorize("hasAuthority('" + Permissions.EXERCISE_COMPLETE + "')")
    @Operation(summary = "Mark an exercise as done",
            description = "Can be done many times a day; each is recorded. The streak "
                    + "counts days of activity, not sessions.")
    public ResponseEntity<StreakResponse> complete(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID exerciseId,
            @Valid @RequestBody(required = false) CompleteExerciseRequest request) {

        return ResponseEntity.ok(exerciseService.complete(caller.id(), exerciseId, request));
    }

    @GetMapping("/streak")
    @PreAuthorize("hasAuthority('" + Permissions.EXERCISE_READ + "')")
    @Operation(summary = "My exercise streak",
            description = "atRisk is true when yesterday counted and today has not yet.")
    public ResponseEntity<StreakResponse> streak(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(exerciseService.streakFor(caller.id()));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('" + Permissions.EXERCISE_READ + "')")
    @Operation(summary = "My recent completions")
    public ResponseEntity<List<ExerciseCompletionResponse>> history(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(exerciseService.historyFor(caller.id(), limit));
    }
}
