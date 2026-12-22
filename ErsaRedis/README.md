# ErsaRedis

Addon for **ErsaAC** that broadcasts alerts across servers through Redis pub/sub.

When a check on one server triggers the configured command marker, ErsaRedis publishes the alert to a Redis channel. Every other server running ErsaRedis receives it and delivers it to its own moderators (console + players with permission).

## Requirements

- ErsaAC with API 1.1.1+
- Java 17+
- Redis server (Standalone mode)

## Installation

1. Put `ErsaRedis-1.0.jar` into the `plugins` folder of every server.
2. Start the servers once to generate `config.yml`.
3. Configure the same Redis host, port, password and `channel` on all servers.
4. Set a unique `server-name` for each server (e.g. `survival-1`, `anarchy-2`).
5. Add the `[redis]` marker to punishment commands in ErsaAC `checks.yml`.

Example `checks.yml`:

```yaml
punish:
  default:
    checks:
      - "Reach"
      - "Hitbox"
    commands:
      - "2:2 [alert]"
      - "2:2 [redis]"
```

The marker is cancelled before console dispatch, so it is not executed as a real command.

Use `/ersa redis reload` after editing `config.yml`.

## Configuration

```yaml
enabled: true
server-name: "server-1"

host: "localhost"
port: 6379
password: ""
database: 0
channel: "ersa:alerts"

connection-timeout-ms: 5000
socket-timeout-ms: 5000
reconnect-delay-ms: 5000
publish-queue-size: 512

command-marker: "[redis]"
skip-own: true
console: true
permission: "ersa.redis.alerts"
prefix: "&b&lErsa &7»"
alert-format: "%prefix% &8[&b%server%&8] &f%player% &7failed &b%check% &7(&fx&b%vl%&7) &8- &f%verbose%"

messages:
  reload-success: "%prefix% &7Config &areloaded&7. Redis: &b%status%"
  reload-failed: "%prefix% &cFailed to reload config, see console."
  status: "%prefix% %status%"
  status-details: "%prefix% &7server: &b%server% &8| &7skip-own: &b%skip_own% &8| &7console: &b%console% &8| &7permission: &b%permission%"
  test-disabled: "%prefix% &cRedis alerts are disabled."
  test-sent: "%prefix% &7Test alert published to channel &b%channel%"
  usage: "%prefix% &7Usage: &b%usage%"
```

### Options

| Option | Description |
|---|---|
| `enabled` | Enables publishing and receiving alerts. |
| `server-name` | Unique name of this server, sent in every alert payload. |
| `host`, `port`, `password`, `database` | Redis connection settings. `password: ""` disables `AUTH`. |
| `channel` | Redis pub/sub channel used by all servers. |
| `connection-timeout-ms`, `socket-timeout-ms` | Connection/socket timeouts. |
| `reconnect-delay-ms` | Delay between subscriber reconnect attempts. |
| `publish-queue-size` | Max alerts waiting to be published while Redis is slow/unavailable. |
| `command-marker` | ErsaAC command marker that triggers publishing. |
| `skip-own` | Do not display alerts whose `server` matches this server's `server-name`. |
| `console` | Print received alerts to the server console. |
| `permission` | Players with this permission receive alerts in chat. |
| `prefix` | Prefix available as `%prefix%`. |
| `alert-format` | Message template. Supports `&` colors and `&#RRGGBB` hex colors. |
| `messages.*` | Command response templates, styled like ErsaAC messages. |

### Placeholders

`%prefix%`, `%server%`, `%player%`, `%uuid%`, `%check%`, `%vl%`, `%verbose%`, `%brand%`, `%version%`, `%sensX%`, `%sensY%`, `%ping%`, `%time%`.

## Commands

| Command | Description |
|---|---|
| `/ersa redis reload` | Reload `config.yml` and reconnect to Redis. |
| `/ersa redis status` | Show Redis connection state and counters. |
| `/ersa redis test [message]` | Publish a test alert to the configured channel. |

### Permissions

- `ersa.commands.redis` — access to `/ersa redis ...` (default: op)
- `ersa.redis.alerts` — receive cross-server alerts in chat (default: op)

## Build

```bash
./gradlew shadowJar
```

The output is `build/libs/ErsaRedis-1.0.jar`. The API jar is expected at `libs/api-1.1.1.jar` and is not shaded into the plugin.
