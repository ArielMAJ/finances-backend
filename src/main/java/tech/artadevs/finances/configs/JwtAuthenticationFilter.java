package tech.artadevs.finances.configs;

import java.io.IOException;

import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tech.artadevs.finances.models.User;
import tech.artadevs.finances.services.JwtService;
import tech.artadevs.finances.services.SessionService.State;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Marks the request of a login that another one ended, so that the answer can say it */
    static final String REPLACED = JwtAuthenticationFilter.class.getName() + ".replaced";

    private static final String BEARER = "Bearer ";

    private final HandlerExceptionResolver handlerExceptionResolver;
    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserDetailsService userDetailsService,
            HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith(BEARER)) {
            try {
                authenticate(request, authHeader.substring(BEARER.length()));
            } catch (RuntimeException exception) {
                handlerExceptionResolver.resolveException(request, response, null, exception);
                return;
            }
        } else {
            try {
                SessionCookie.read(request).ifPresent(token -> authenticateWithCookie(request, token));
            } catch (DataAccessException exception) {
                // Without knowing if the login still works, nobody gets in
                handlerExceptionResolver.resolveException(request, response, null, exception);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /** Browsers send the cookie by themselves, so one that no longer works can't get in the way of a new login */
    private void authenticateWithCookie(HttpServletRequest request, String jwt) {
        try {
            authenticate(request, jwt);
        } catch (JwtException | AuthenticationException | IllegalArgumentException exception) {
            logger.debug("Ignored the cookie of a login that is not valid");
        }
    }

    private void authenticate(HttpServletRequest request, String jwt) {
        final String userEmail = jwtService.extractUsername(jwt);
        if (userEmail == null || SecurityContextHolder.getContext().getAuthentication() != null)
            return;

        UserDetails userDetails = userDetailsService.loadUserByUsername(userEmail);
        // A token outlives the account, so a deleted or disabled one is refused here
        if (!userDetails.isEnabled())
            return;
        State state = jwtService.use(jwt, (User) userDetails);
        if (state != State.ACTIVE) {
            if (state == State.REPLACED)
                request.setAttribute(REPLACED, true);
            return;
        }

        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.getAuthorities());
        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authToken);
    }
}
