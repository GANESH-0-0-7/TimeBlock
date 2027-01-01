package com.timeblock.user.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    public record Profile(UUID userId, String username, String displayName, String bio, String location, String website,
                          List<String> skills, boolean hasAvatar, long followers, long following, Instant joinedAt) {}

    public record ProfileView(Profile profile, boolean followedByMe) {}

    public record UpdateProfile(@Size(max = 80) String displayName, @Size(max = 500) String bio,
                                @Size(max = 100) String location,
                                @Size(max = 200) @Pattern(regexp = "^$|^https?://.*", message = "must start with http:// or https://") String website,
                                @Size(max = 20) List<@NotBlank @Size(max = 40) String> skills) {}

    public record Page(List<Profile> items, long total, int page) {}
}
