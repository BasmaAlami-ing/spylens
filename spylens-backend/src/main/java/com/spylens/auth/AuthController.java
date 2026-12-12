package com.spylens.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication", description = "Création de compte et connexion JWT")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) { this.authService = authService; }

    // -----------------------------------------------------------------------
    // POST /auth/register
    // -----------------------------------------------------------------------
    @PostMapping("/register")
    @SecurityRequirements   // pas de JWT requis pour s'inscrire
    @Operation(
        summary = "Créer un compte",
        description = "Enregistre un nouvel utilisateur avec email et mot de passe (min 8 caractères)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Compte créé",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = MessageResponse.class),
                examples = @ExampleObject(value = """
                    {"message": "Account created successfully."}
                    """))),
        @ApiResponse(responseCode = "400", description = "Email invalide ou mot de passe trop court",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = MessageResponse.class),
                examples = @ExampleObject(value = """
                    {"message": "email: must be a well-formed email address"}
                    """))),
        @ApiResponse(responseCode = "409", description = "Email déjà utilisé",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = MessageResponse.class),
                examples = @ExampleObject(value = """
                    {"message": "Email already used: alice@example.com"}
                    """)))
    })
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody AuthRequest req) {
        authService.register(req);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("Account created successfully."));
    }

    // -----------------------------------------------------------------------
    // POST /auth/login
    // -----------------------------------------------------------------------
    @PostMapping("/login")
    @SecurityRequirements   // pas de JWT requis pour se connecter
    @Operation(
        summary = "Se connecter et obtenir un token JWT",
        description = "Retourne un token JWT valable 24 heures à inclure dans le header `Authorization: Bearer <token>`."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Connexion réussie — token JWT retourné",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = AuthResponse.class),
                examples = @ExampleObject(value = """
                    {"token": "eyJhbGciOiJIUzI1NiJ9..."}
                    """))),
        @ApiResponse(responseCode = "401", description = "Email ou mot de passe incorrect",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = MessageResponse.class),
                examples = @ExampleObject(value = """
                    {"message": "Invalid email or password."}
                    """)))
    })
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    // -----------------------------------------------------------------------
    // GET /auth/me
    // -----------------------------------------------------------------------
    @GetMapping("/me")
    @Operation(
        summary = "Profil de l'utilisateur connecté",
        description = "Route protégée — nécessite un token JWT valide."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Utilisateur authentifié",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = MessageResponse.class),
                examples = @ExampleObject(value = """
                    {"message": "Logged in as: alice@example.com"}
                    """))),
        @ApiResponse(responseCode = "401", description = "Token absent ou expiré",
            content = @Content)
    })
    public ResponseEntity<MessageResponse> me(@AuthenticationPrincipal UserDetails ud) {
        return ResponseEntity.ok(new MessageResponse("Logged in as: " + ud.getUsername()));
    }
}
