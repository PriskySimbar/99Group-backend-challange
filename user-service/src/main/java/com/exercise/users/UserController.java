package com.exercise.users;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/users")
@Validated
public class UserController {
    private final UserRepository users;

    UserController(UserRepository users) {
        this.users = users;
    }

    record UserResponse(boolean result, User user) {}
    record UsersResponse(boolean result, List<User> users) {}

    @GetMapping
    UsersResponse list(@RequestParam(defaultValue = "1") @Min(1) int pageNum,
                       @RequestParam(defaultValue = "10") @Min(1) int pageSize) {
        var page = PageRequest.of(pageNum - 1, pageSize);
        return new UsersResponse(true, users.findAllByOrderByCreatedAtDescIdDesc(page));
    }

    @GetMapping("/{id}")
    UserResponse find(@PathVariable @Min(1) int id) {
        return new UserResponse(true, users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")));
    }

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    UserResponse create(@RequestParam @NotBlank String name) {
        return new UserResponse(true, users.save(new User(name)));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, Object> invalidInput(ConstraintViolationException error) {
        return Map.of("result", false, "message", error.getMessage());
    }
}
