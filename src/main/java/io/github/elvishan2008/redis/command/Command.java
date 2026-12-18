package io.github.elvishan2008.redis.command;

import io.github.elvishan2008.redis.protocol.RespValue;
import java.util.List;

/** One Redis command. {@code args} excludes the command name and is binary safe. */
@FunctionalInterface
public interface Command {

    RespValue execute(List<byte[]> args);
}
