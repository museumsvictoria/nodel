# Nodel REST API guide

Start with `GET /REST/nodes` to find the nodes on a host. Open `GET /REST?schema` to see the services that host provides, even if your installation has no `api.htm` or `api.xml` page. Each node also has its own schema. Its recipe determines which actions you can call, events you can read and settings you can change.

[Quick start](#quick-start) · [Actions and events](#actions-and-events) · [Host reference](#host-reference) · [Logs and polling](#logs-and-polling) · [Parameters and remote bindings](#parameters-and-remote-bindings) · [Scripts and files](#scripts-and-files) · [Node administration](#node-administration) · [Troubleshooting](#troubleshooting) · [Example recipe](#example-recipe)

## Quick start

Use the origin of the Nodel web interface, including its port. The examples use a local host on port 8085 and a node named `Gallery One`. Substitute your own names or use the [example recipe](#example-recipe) on a test host. The shell blocks use Bash and curl. Commands that process JSON also use [jq](https://jqlang.org/).

```sh
host='http://127.0.0.1:8085'
curl -fsS "$host/REST/nodes"
```

The response is an object keyed by node name. This host is running one node.

```json
{
  "Gallery One": {
    "name": "Gallery One",
    "desc": "REST example",
    "started": "2026-12-29T15:42:14.727+11:00",
    "nodelVersion": "2.2.1"
  }
}
```

Set `node` once for the rest of the examples. Use `%20` for a space in a path segment. For query parameters, let curl encode the value with `-G --data-urlencode`.

```sh
node="$host/nodes/Gallery%20One/REST"
curl -fsS "$node"
curl -fsS "$host/REST?schema" | jq '.services | keys'
curl -fsS "$node?schema" | jq '.services | keys'
curl -fsS "$node/actions" | jq 'keys'
curl -fsS "$node/events" | jq 'keys'
```

- **Host** — `/REST` returns `started` and `nodes`. `/REST/nodes` returns just the local node map.
- **Node** — `/nodes/Gallery%20One/REST` and `/REST/nodes/Gallery%20One` both resolve to the same node. Append `/actions`, `/events` or another service to either path.
- **Status** — the node root gives its description, version and start time when available. For device status, look for a recipe event such as `Status`. Its latest value is in `arg`. There is no general `/status` service.
- **Schema** — `?schema` describes the resolved object. `services` lists callable paths. `properties` describes data in a response. Use `?schema` on read paths only. Nodel resolves the path **before** returning its schema, so appending it to a command can still run that command.

> **Treat the host as an administration interface.** Anyone with unrestricted access can change files, run Python and remove nodes. Keep it on a trusted network and restrict access. Test writes on a disposable node. An action or event can affect connected equipment.

### Request conventions

The `REST` segment must be uppercase. Service names are case-insensitive. Use names from the returned maps for nodes, actions and events. The HTTP server decodes the path before splitting it, so even `%2F` becomes a path separator.

The dispatcher accepts GET and POST. Use **GET for reads** and **POST for changes**. Both can reach the same service, so avoid following or sharing GET links that perform writes. Curl's `-d` and `--data-binary` select POST automatically.

| What you send | Example body | Where it goes |
| --- | --- | --- |
| Named arguments as a JSON object | `{"arg":30}` | Action call or event emission |
| Whole JSON document | `{"interval":30,"enabled":true}` | `/params/save` or the corresponding binding document for `/remote/save` |
| File bytes | `--data-binary @guide.txt` | `/files/save` with `path` in the query string |

Use `Content-Type: application/json` for JSON. For named arguments, a matching JSON field overrides a query argument. Unknown names can be ignored. Most responses are JSON. A command with no return value normally replies with HTTP 200 and `true`. Check the resulting state or logs separately, especially for asynchronous changes.

## Actions and events

An **action** asks the recipe to do something. An **event** publishes a value to listeners. Use the following paths under the node root, replacing `{name}` with a key from the appropriate map.

| Method | Node path | Input or result |
| --- | --- | --- |
| GET | `/actions` or `/events` | Map keyed by action or event name. |
| GET | `/actions/{name}` or `/events/{name}` | One record including the last argument when available. |
| GET | `/actions/{name}/schema` or `/events/{name}/schema` | Input schema for the named action or event. |
| POST | `/actions/{name}/call` | Send `{"arg":30}` or `{}` for an action without an argument. Returns `true`. |
| POST | `/events/{name}/emit` | Send a value such as `{"arg":0}`. Returns `true`. |

Read the definition and expected argument before sending either command.

```sh
curl -fsS "$node/actions/SetInterval"
curl -fsS "$node/actions/SetInterval/schema"
curl -fsS "$node/events/Status"
curl -fsS "$node/events/Status" | jq '.arg'
curl -fsS "$node/events/LogLevel/schema"
```

The action and event maps contain records with `name`, `title`, `seq` and optional fields such as `desc`, `caution`, `schema` and `arg`. Events can also include `timestamp`. A point that has never received a value can have `seq: 0` and omit `arg`. Read `arg` from the record itself. Appending `/arg` to the URL gives a 404. For the sample `Status` event, `jq '.arg'` returns `{"level":0,"message":"Ready"}`.

For the example recipe, `/actions/SetInterval/schema` returns `{"type":"object","properties":{"arg":{"type":"integer"}}}`. This `/schema` service describes the input, while `?schema` describes the service object.

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"arg":30}' "$node/actions/SetInterval/call"
curl -fsS -H 'Content-Type: application/json' -d '{}' "$node/actions/Ping/call"
curl -fsS -H 'Content-Type: application/json' -d '{"arg":0}' "$node/events/LogLevel/emit"
curl -fsS "$node/events/LogLevel" | jq '.arg, (.arg | type)'
```

The last command should print `0` and `"number"`. For these endpoints, `?arg=0` passes the string `"0"`. Send a JSON body to preserve the type. Other valid shapes include `{"arg":false}`, `{"arg":[1,2]}` and `{"arg":{"level":0,"message":"Ready"}}`. Match the recipe's schema. An event emission can overwrite the last published value.

### Windows Command Prompt

This example uses `cmd.exe` at an interactive prompt. In a `.bat` file, double each percent sign in the URL (for example, `%%20`).

```bat
curl.exe -fsS -H "Content-Type: application/json" -d "{\"arg\":0}" "http://127.0.0.1:8085/nodes/Gallery%20One/REST/events/LogLevel/emit"
curl.exe -fsS "http://127.0.0.1:8085/nodes/Gallery%20One/REST/events/LogLevel"
```

### Send the same command to several nodes

Check the event and its schema on each node first. Use one request per node. This loop prints each result and stops at the first HTTP or transport error. Earlier changes remain in effect.

```sh
for name in 'Gallery One' 'Gallery Two'; do
  id=$(jq -rn --arg name "$name" '$name | @uri')
  printf '%s ' "$name"
  curl -fsS -H 'Content-Type: application/json' -d '{"arg":0}' \
    "$host/nodes/$id/REST/events/LogLevel/emit" || break
  printf '\n'
done
```

## Host reference

All paths in this table start at the web origin. Use `/REST/nodes` to manage local nodes and `/REST/nodeURLs` to find nodes on other hosts.

| GET path | Response and use |
| --- | --- |
| `/REST` | Object with host `started` and local `nodes`. |
| `/REST/nodes` | Map of node names to summaries. An empty host returns `{}`. |
| `/REST/nodes/{name}` | One summary with `name`, `started`, `nodelVersion` and optional `desc`. |
| `/REST/nodeURLs` | Array of `{"node":"Gallery One","address":"http://…/nodes/GalleryOne/"}` records. Optional `filter` matches a case-insensitive substring of the node name. A node can have multiple addresses. |
| `/REST/nodeURLsForNode` | Pass `name` for one node. Same array format, possibly empty. |
| `/REST/allNodes` | Array of discovery advertisements. Entries can be opaque strings. Prefer `nodeURLs` for usable HTTP addresses. |
| `/REST/discovery` | Discovery implementation object, which can appear as plain text. |
| `/REST/diagnostics` | Runtime details including `uptime` in milliseconds, `hostname`, `availableProcessors` and memory in bytes. May disclose paths and system properties. |
| `/REST/diagnostics/measurements` | Array of histories with `name`, `isRate`, `capacity` and `values`. |
| `/REST/logs` and `/REST/warningLogs` | Arrays of host log records. See [Logs and polling](#logs-and-polling). |
| `/REST/recipes/list` | Array of recipe folders with `path`, `modified` and optional `readme`. Use `path` for creation or updates. |
| `/REST/toolkit` | Object with the Python toolkit source in `script`. |

```sh
curl -fsS -G "$host/REST/nodeURLs" --data-urlencode 'filter=gallery'
curl -fsS -G "$host/REST/nodeURLsForNode" --data-urlencode 'name=Gallery One'
curl -fsS "$host/REST/diagnostics" | jq '{hostname,uptime,freeMemory}'
curl -fsS "$host/REST/recipes/list" | jq '.[].path'
```

The node root also exposes `/nodeURLs`, `/allNodes` and `/autoDNS` for discovery. To work with an advertised node, use its reachable `address` ending in `/` and append `REST`. Discovery alone does not make a remote node part of the local `/REST/nodes` map.

## Logs and polling

```sh
curl -fsS "$host/REST/logs?from=0&max=20"
curl -fsS "$host/REST/warningLogs?from=0&max=20"
curl -fsS "$node/console?from=0&max=20"
curl -fsS "$node/logs?from=0&max=20"
curl -fsS "$node/activity?from=0"
```

| Stream | What each row contains |
| --- | --- |
| Host `/logs` | `seq`, `timestamp`, `level`, `thread`, `tag`, `message` and optional `error`. |
| Host `/warningLogs` | Same format. This version filters **strictly above** WARN, so read `/logs` to include warnings. |
| Node `/console` | Script output with `seq`, `timestamp`, `console` and `comment`. |
| Node `/logs` | Action, event and binding history with `seq`, `timestamp`, `source`, `type`, `alias` and optional `arg`. |
| Node `/activity` | Latest local and remote point and binding states, in a similar row format. Uninitialised points may omit `timestamp` and `arg`. |

For logs and console, `from` is an inclusive minimum sequence number. Set a positive `max` explicitly. Results arrive newest first, so a small limit can skip older rows during bursts. The node keeps up to 1,000 rows per log or console buffer. Node `/logs` and `/console` also accept `timeout` in milliseconds to wait when there are no matching rows.

To wait for the next console output, take the largest `seq` plus one. Keep separate cursors per node and stream. Reset after a node is replaced. A timeout can return `[]`.

```sh
next=$(curl -fsS "$node/console?from=0&max=1" | jq 'if length == 0 then 0 else .[0].seq + 1 end')
curl -fsS "$node/console?from=$next&max=1000&timeout=5000"
```

`/activity` takes only `from`. Use it to refresh a dashboard when only the latest values matter. Its sequence numbers are independent of the log and console cursors. Take the maximum across the entire array before advancing.

## Parameters and remote bindings

The paths below are relative to `node`. Read the values and schema first.

```sh
curl -fsS "$node/local"
curl -fsS "$node/local/schema"
curl -fsS "$node/params"
curl -fsS "$node/params/schema"
curl -fsS "$node/remote"
curl -fsS "$node/remote/schema"
```

- `/local` describes the recipe's local `actions` and `events`. Use `/actions` and `/events` for their latest arguments.
- `/params` contains saved parameter values keyed by name. It can be `{}` even when the schema declares parameters.
- `/remote` contains two maps, `actions` and `events`, keyed by the recipe's local aliases. An unconfigured alias can have an empty object.
- Each `/schema` returns an object describing the available settings or points under `properties`.

> **Both save operations replace a whole section and re-run the script.** Preserve unrelated keys and keep a backup. Send the document directly, without an outer `value`, `params` or `remote` key. A successful save returns `true`.

### Change one parameter

For a node with just `interval` and `enabled`, a complete document might be `{"interval":30,"enabled":true}`. This example preserves the other saved settings. Use a private working directory for configuration and script backups.

```sh
curl -fsS "$node/params" -o params.before.json &&
  jq '.interval = 30' params.before.json > params.next.json &&
  curl -fsS -H 'Content-Type: application/json' --data-binary @params.next.json "$node/params/save"
curl -fsS "$node/params"
```

### Connect to another node

Here `SetOther` is the local alias for the `SetInterval` action on `Gallery Two`. The local alias `OtherStatus` receives that node's `Status` event.

```json
{
  "actions": {"SetOther": {"node": "Gallery Two", "action": "SetInterval"}},
  "events": {"OtherStatus": {"node": "Gallery Two", "event": "Status"}}
}
```

Update the two aliases in the existing document. The other node must advertise the target action and event.

```sh
curl -fsS "$node/remote" -o remote.before.json &&
  jq '.actions.SetOther = {"node":"Gallery Two","action":"SetInterval"} |
      .events.OtherStatus = {"node":"Gallery Two","event":"Status"}' \
    remote.before.json > remote.next.json &&
  curl -fsS -H 'Content-Type: application/json' --data-binary @remote.next.json "$node/remote/save"
curl -fsS "$node/remote"
curl -fsS "$node/remoteActions"
curl -fsS "$node/remoteEvents"
```

`/remoteActions` and `/remoteEvents` return maps of live bindings. Inspect one with `/remoteActions/SetOther` or `/remoteEvents/OtherStatus`. Look for `node`, `action` or `event`, and `bindingState`. An alias might be absent until configured. Discovery can take time. Check for `Wired` after saving. A saved target alone does not confirm a connection.

## Scripts and files

| GET path under the node | Response |
| --- | --- |
| `/script` | Object with `modified` and the script text in `script`. |
| `/script/raw` | The script text itself. The HTTP header can still say `application/json`. |
| `/files` | Recursive array of `path` and `modified` records. Hidden items and `.nodel` are skipped. |
| `/files/contents?path=…` | File bytes. Use a path relative to the node directory. |

```sh
curl -fsS "$node/script" | jq '.modified'
curl -fsS "$node/script/raw" -o script.before.py
curl -fsS "$node/files" | jq '.[].path'
curl -fsS -G "$node/files/contents" --data-urlencode 'path=script.py' -o script.download.py
```

### Save a script

The node monitors `script.py` for changes. Saving can run the new code. Keep the original and review the replacement before uploading. The server makes a backup of the current script and expects a JSON object containing the full new `script` string.

```sh
cp script.before.py script.next.py
# Edit script.next.py and review it before continuing.
jq -Rs '{script: .}' script.next.py > script.next.json &&
  curl -fsS -H 'Content-Type: application/json' --data-binary @script.next.json "$node/script/save"
```

Check `/console` after reload for script errors. For administrators, POST `/eval` accepts a Python expression in `expr` and returns its result. POST `/exec` accepts Python statements in `code` and returns `true` on success. Both run in the node interpreter. Never pass untrusted input to either service.

### Upload and read back a file

Choose a new path. Uploading replaces an existing file at that path. Put `path` in the URL for uploads and send the actual bytes in the body, without a JSON wrapper or multipart form.

```sh
printf 'REST test\n' > guide.txt
curl -fsS -H 'Content-Type: application/octet-stream' --data-binary @guide.txt \
  "$node/files/save?path=notes%2Fguide.txt"
curl -fsS -G "$node/files/contents" --data-urlencode 'path=notes/guide.txt' -o readback.txt
cmp guide.txt readback.txt
```

A successful `cmp` prints nothing. To delete only that test file, POST the relative path as JSON. The server can also remove the parent directory if it becomes empty.

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"path":"notes/guide.txt"}' "$node/files/delete"
```

## Node administration

Use an isolated host and a unique name. These steps operate on a temporary node. Run one step at a time. A `true` result acknowledges the request. Folder scans and script startup can take several seconds.

### Create a node

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"value":"GuideTemp"}' "$host/REST/newNode"
temp="$host/nodes/GuideTemp/REST"
curl -fsS "$host/REST/nodes"
```

Use `value` for the name. To start from a recipe, include `base` in the same request, for example `{"value":"Gallery Two","base":"Demo"}` if `/REST/recipes/list` includes `Demo`. Use the exact `path` string. Omit `base` for the host's default node. Wait for the new name and a start time before continuing.

### Update from a recipe

This copies files over the existing node and can replace local edits. Back up the node first. Skip this example unless the recipe list includes `Demo`.

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"path":"Demo"}' "$temp/update"
```

### Restart and check the start time

`/hasRestarted` returns an object with a `timestamp`. Pass the previous timestamp and a positive `timeout` in milliseconds to wait for a change. Use `--data-urlencode` to preserve the plus sign in a timezone offset.

```sh
before=$(curl -fsS "$temp/hasRestarted?timeout=1000" | jq -r '.timestamp')
curl -fsS -H 'Content-Type: application/json' -d '{}' "$temp/restart"
curl -fsS -G "$temp/hasRestarted" --data-urlencode "timestamp=$before" --data-urlencode 'timeout=15000'
```

If the returned timestamp is unchanged, repeat the last read and check the console. A restart runs in the background.

### Rename

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"value":"GuideRenamed"}' "$temp/rename"
curl -fsS "$host/REST/nodes"
```

Renaming closes the old node and renames its folder. Wait for `GuideRenamed` to appear and use the new URL. Review references to the old name in other nodes.

### Remove

> **Permanent deletion.** This closes the node and deletes its directory and contents. Verify the name and backup before running the command. Use only the disposable node created above.

```sh
curl -fsS -H 'Content-Type: application/json' -d '{"confirm":true}' "$host/nodes/GuideRenamed/REST/remove"
curl -fsS "$host/REST/nodes"
```

## Troubleshooting

Use `curl -i` without `-f` to see the HTTP status, headers and error body. Try requesting an unknown service on the sample node.

```sh
curl -i "$node/missing"
```

The server returns HTTP 404 with a body like `{"error":"EndpointNotFoundException","message":"'/missing' not found."}`.

| Symptom | What to check |
| --- | --- |
| 404 for a node or service | Check the origin, uppercase `REST`, encoded names and the keys in the parent map. A missing node can return `NotFound`. Check `?schema` on the root to distinguish properties from services. |
| 500 | Inspect `error`, `message` and any nested `cause`. Unsupported HTTP methods, invalid arguments, script exceptions and failed file operations can all produce 500. A missing or false `confirm` on `/remove` also fails. |
| HTTP 200, unexpected value | Check the argument key and type, then read the value back. For a command, check the console and device feedback before retrying. |
| JSON parser fails | Inspect the body first. Script text, file downloads and some service objects can return unquoted text or bytes. Use `/recipes/list` to list recipes. |
| No activity or bindings | Confirm the recipe has loaded, inspect `/console` and check the target node's advertised URLs and point names. |

## Example recipe

To try the examples without controlling a device, use this `script.py` on two fresh test nodes named `Gallery One` and `Gallery Two`. The action logs the requested interval. It does not start a timer. The example does not require an installed `Demo` recipe.

```python
"""REST example"""
param_interval = Parameter({'schema': {'type': 'integer'}})
param_enabled = Parameter({'schema': {'type': 'boolean'}})
local_event_LogLevel = LocalEvent({'schema': {'type': 'integer'}})
local_event_Status = LocalEvent({'schema': {'type': 'object'}})

def local_action_SetInterval(arg):
    """{'schema': {'type': 'integer'}}"""
    console.info('Interval is %s' % arg)

def local_action_Ping():
    console.info('pong')

remote_action_SetOther = RemoteAction({'schema': {'type': 'integer'}})

def remote_event_OtherStatus(arg):
    console.info('Status changed')

def main():
    local_event_Status.emit({'level': 0, 'message': 'Ready'})
    console.info('Started')
```

## Implementation and version

Checked against [Nodel 2.2.1 development source at 3c4329b](https://github.com/museumsvictoria/nodel/tree/3c4329b217e60b04076642a514195f038464e6c1). For another build, start with its host and node schemas.

- [HTTP routing and host services][http], [REST dispatch and argument handling][rest]
- [Node services and polling][base], [actions][actions] and [events][events]
- [Python node configuration and administration][py], [files][files] and [recipes][recipes]
- Related questions about [finding the reference](https://github.com/museumsvictoria/nodel/issues/202) and [passing typed arguments](https://github.com/museumsvictoria/nodel/discussions/432)

[http]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-jyhost/src/main/java/org/nodel/jyhost/NodelHostHTTPD.java
[rest]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-framework/src/main/java/org/nodel/rest/REST.java
[base]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-framework/src/main/java/org/nodel/host/BaseNode.java
[actions]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-framework/src/main/java/org/nodel/core/NodelServerAction.java
[events]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-framework/src/main/java/org/nodel/core/NodelServerEvent.java
[py]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-jyhost/src/main/java/org/nodel/jyhost/PyNode.java
[files]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-jyhost/src/main/java/org/nodel/jyhost/FilesEndPoint.java
[recipes]: https://github.com/museumsvictoria/nodel/blob/3c4329b217e60b04076642a514195f038464e6c1/nodel-jyhost/src/main/java/org/nodel/jyhost/RecipesEndPoint.java
