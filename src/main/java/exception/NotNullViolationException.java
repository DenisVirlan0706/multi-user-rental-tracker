package exception;

public class NotNullViolationException extends ConstraintViolationException{
     public NotNullViolationException (String message, Throwable cause){super(message,cause);}
}
