package exception;

public class UniqueViolationException extends ConstraintViolationException{
      public UniqueViolationException (String message, Throwable cause){super(message, cause);}

}
