package testapp;

import org.springframework.stereotype.Service;

@Service
public class EchoService {

    public Object echo(Object value) {
        return value;
    }
}
