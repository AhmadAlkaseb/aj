package dk.exam.p5graphql;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

@Component
public class GraphqlErrorHandler extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable exception, DataFetchingEnvironment environment) {
        ErrorType type;
        String message;
        if (exception instanceof AccessDeniedException || exception instanceof AuthenticationCredentialsNotFoundException) {
            type = ErrorType.UNAUTHORIZED;
            message = "Authentication required";
        } else if (exception instanceof IllegalArgumentException) {
            type = ErrorType.BAD_REQUEST;
            message = "Invalid input or credentials";
        } else {
            type = ErrorType.INTERNAL_ERROR;
            message = "Internal server error";
        }
        return GraphqlErrorBuilder.newError(environment).errorType(type).message(message).build();
    }
    
}
