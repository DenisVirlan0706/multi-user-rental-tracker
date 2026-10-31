package exception;

public class ForeignKeyViolationException extends ConstraintViolationException{
       public ForeignKeyViolationException (String message, Throwable cause){super(message, cause);}

}
