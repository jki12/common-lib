package testapp;

import org.springframework.stereotype.Service;

@Service
public class EchoService {

    public Object echo(Object value) {
        return value;
    }

    public Object first(Object first, Object second, Object third) {
        return first;
    }

    public void nothing() {
    }

    public int zero() {
        return 0;
    }

    public Object fail(RuntimeException exception) {
        throw exception;
    }
}
