package com.timeblock.user.service;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.config.JsonCache;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.user.dto.UserDtos;
import com.timeblock.user.entity.Profile;
import com.timeblock.user.repository.ProfileRepository;
import feign.FeignException;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class ProfileService {
    public record Avatar(byte[] data, String type) {}

    private final ProfileRepository profiles;
    private final AuthClient auth;
    private final JsonCache cache;

    public ProfileService(ProfileRepository profiles, AuthClient auth, JsonCache cache) {
        this.profiles = profiles;
        this.auth = auth;
        this.cache = cache;
    }

    public Profile ensure(UUID id, String username) {
        return profiles.findById(id).orElseGet(() -> {
            Profile p = new Profile();
            p.setUserId(id);
            p.setUsername(username);
            return profiles.saveAndFlush(p);
        });
    }

    /** Falls back to the auth service so profiles work even before the registration event arrives. */
    private Profile byName(String username) {
        return profiles.findByUsernameIgnoreCase(username).orElseGet(() -> {
            try {
                var account = auth.byUsername(username);
                return ensure(account.id(), account.username());
            } catch (FeignException.NotFound e) {
                throw ApiException.notFound("User not found");
            }
        });
    }

    public UserDtos.ProfileView view(String username, CurrentUser viewer) {
        var profile = cache.get("profile:" + username.toLowerCase(), UserDtos.Profile.class, () -> map(byName(username)));
        boolean followed = viewer != null && profiles.follows(viewer.id(), profile.userId());
        return new UserDtos.ProfileView(profile, followed);
    }

    public UserDtos.Profile me(CurrentUser user) { return map(ensure(user.id(), user.username())); }

    public UserDtos.Profile update(CurrentUser user, UserDtos.UpdateProfile request) {
        Profile p = ensure(user.id(), user.username());
        p.setDisplayName(request.displayName());
        p.setBio(request.bio());
        p.setLocation(request.location());
        p.setWebsite(request.website());
        if (request.skills() != null) {
            p.getSkills().clear();
            p.getSkills().addAll(new HashSet<>(request.skills()));
        }
        cache.evict("profile:" + user.username().toLowerCase());
        return map(p);
    }

    public void setAvatar(CurrentUser user, MultipartFile file) {
        try {
            byte[] data = file.getBytes();
            String type = imageType(data);
            if (type == null) throw ApiException.badRequest("Avatar must be a PNG or JPEG image");
            Profile p = ensure(user.id(), user.username());
            p.setAvatar(data);
            p.setAvatarType(type);
            cache.evict("profile:" + user.username().toLowerCase());
        } catch (java.io.IOException e) {
            throw ApiException.badRequest("Could not read upload");
        }
    }

    /** Decided from the file's magic bytes, never from the client supplied content type. */
    static String imageType(byte[] d) {
        if (d.length > 8 && (d[0] & 0xff) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 3 && (d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xd8 && (d[2] & 0xff) == 0xff) return "image/jpeg";
        return null;
    }

    @Transactional(readOnly = true)
    public Avatar avatar(String username) {
        return profiles.findByUsernameIgnoreCase(username).filter(p -> p.getAvatar() != null)
                .map(p -> new Avatar(p.getAvatar(), p.getAvatarType()))
                .orElseThrow(() -> ApiException.notFound("No avatar"));
    }

    public void follow(CurrentUser user, String username, boolean follow) {
        Profile me = ensure(user.id(), user.username());
        Profile other = byName(username);
        if (me.getUserId().equals(other.getUserId())) throw ApiException.badRequest("You cannot follow yourself");
        if (follow) profiles.follow(me.getUserId(), other.getUserId());
        else profiles.unfollow(me.getUserId(), other.getUserId());
        cache.evict("profile:" + username.toLowerCase());
        cache.evict("profile:" + user.username().toLowerCase());
    }

    public List<String> followers(String username) { return profiles.followerNames(byName(username).getUserId()); }

    public List<String> following(String username) { return profiles.followingNames(byName(username).getUserId()); }

    @Transactional(readOnly = true)
    public UserDtos.Page search(String q, int page) {
        var result = profiles.findByUsernameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(q, q,
                PageRequest.of(Math.max(page, 0), 24, Sort.by("username")));
        return new UserDtos.Page(result.map(this::map).getContent(), result.getTotalElements(), result.getNumber());
    }

    private UserDtos.Profile map(Profile p) {
        return new UserDtos.Profile(p.getUserId(), p.getUsername(), p.getDisplayName(), p.getBio(), p.getLocation(),
                p.getWebsite(), p.getSkills().stream().sorted().toList(), p.getAvatar() != null,
                profiles.followerCount(p.getUserId()), profiles.followingCount(p.getUserId()), p.getCreatedAt());
    }
}
