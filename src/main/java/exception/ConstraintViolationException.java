package exception;

public class ConstraintViolationException extends RepositoryException{
     public ConstraintViolationException(String message, Throwable cause){super(message, cause);}
}
