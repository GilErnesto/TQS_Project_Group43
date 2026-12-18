"""Sends the Gherkin features and their Cucumber results to Xray Cloud.

1. Imports the .feature files, so Xray creates or updates one Cucumber Test per scenario. A feature tagged with a
   story key (for example @SCRUM-41) gets its Tests linked to that story, which then shows them in Test Coverage.
2. Exports those Tests back to learn the tag Xray uses for each one (for example @TEST_SCRUM-1500).
3. Adds that tag to each scenario of the Cucumber JSON report and imports the results as a Test Execution.

Usage: xray_cucumber.py <features dir> <cucumber.json> <project key>
Needs XRAY_CLIENT_ID and XRAY_CLIENT_SECRET in the environment.
"""

import io
import json
import os
import pathlib
import re
import sys
import urllib.error
import urllib.request
import uuid
import zipfile

XRAY = "https://xray.cloud.getxray.app/api/v2"


def call(path, token=None, body=None, content_type="application/json"):
    headers = {"Content-Type": content_type}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(XRAY + path, data=body, headers=headers, method="POST" if body else "GET")
    try:
        with urllib.request.urlopen(request) as response:
            return response.read()
    except urllib.error.HTTPError as error:
        sys.exit(f"::error::Xray {path} answered {error.code}: {error.read().decode(errors='replace')}")


def features_zip(features_dir, project):
    """Zips the features. A story tag before 'Feature:' is also written with the REQ_ prefix, so the story is
    found whether or not Xray is set up with a requirement prefix."""
    story = re.compile(rf"@({re.escape(project)}-\d+)\b")
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        for path in sorted(pathlib.Path(features_dir).rglob("*.feature")):
            lines, header = [], True
            for line in path.read_text(encoding="utf-8").splitlines():
                if header and line.lstrip().startswith("@"):
                    line += "".join(f" @REQ_{key}" for key in story.findall(line))
                if line.lstrip().startswith("Feature:"):
                    header = False
                lines.append(line)
            archive.writestr(path.relative_to(features_dir).as_posix(), "\n".join(lines) + "\n")
    return buffer.getvalue()


def multipart(field, filename, data):
    boundary = uuid.uuid4().hex
    body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"{field}\"; filename=\"{filename}\"\r\n"
            f"Content-Type: application/octet-stream\r\n\r\n").encode() + data + f"\r\n--{boundary}--\r\n".encode()
    return body, f"multipart/form-data; boundary={boundary}"


def test_tags(token, keys):
    """Maps each scenario name to the tag Xray gives its Test, read from Xray's own export of those Tests."""
    exported = call("/export/cucumber?keys=" + ";".join(keys), token)
    names = {}
    with zipfile.ZipFile(io.BytesIO(exported)) as archive:
        for name in archive.namelist():
            tags = []
            for line in archive.read(name).decode("utf-8").splitlines():
                line = line.strip()
                if line.startswith("@"):
                    tags += line.split()
                    continue
                scenario = re.match(r"Scenario( Outline)?:\s*(.+)", line)
                if scenario:
                    tag = next((t for t in tags if any(t.endswith(k) for k in keys)), None)
                    if tag:
                        names[scenario.group(2).strip()] = tag
                if not line.startswith("#"):
                    tags = []
    return names


def result_tag(name, tags):
    name= name.strip()
    if name in tags:
        return tags[name]
    for template, tag in tags.items():
        parts= re.split(r"<[^>]+>", template)
        if len(parts) > 1 and re.fullmatch(".+".join(re.escape(part) for part in parts), name):
            return tag
    return None


def main(features_dir, results_file, project):
    token = call("/authenticate", body=json.dumps({"client_id": os.environ["XRAY_CLIENT_ID"],
                                                  "client_secret": os.environ["XRAY_CLIENT_SECRET"]}).encode())
    token = token.decode().strip('"')

    body, content_type = multipart("file", "features.zip", features_zip(features_dir, project))
    imported = json.loads(call(f"/import/feature?projectKey={project}", token, body, content_type))
    for error in imported.get("errors", []):
        print(f"::warning::{error}")
    keys = [test["key"] for test in imported.get("updatedOrCreatedTests", [])]
    print(len(keys), "Cucumber Tests created or updated:", ", ".join(keys))
    if not keys:
        sys.exit("::error::Xray did not return any Cucumber Test")

    tags = test_tags(token, keys)
    features = json.loads(pathlib.Path(results_file).read_text(encoding="utf-8"))
    missing = set()
    for feature in features:
        kept = []
        for element in feature.get("elements", []):
            if element.get("type") == "scenario":
                tag = result_tag(element["name"], tags)
                if not tag:
                    missing.add(element["name"])
                    continue
                element.setdefault("tags", []).append({"name": tag, "line": element.get("line", 0) - 1})
            kept.append(element)
        feature["elements"] = kept if any(e.get("type") == "scenario" for e in kept) else []
    features = [feature for feature in features if feature["elements"]]
    for name in sorted(missing):
        print(f"::warning::No Xray Test found for scenario '{name}', its result is not sent")

    execution = json.loads(call("/import/execution/cucumber", token, json.dumps(features).encode()))
    print("Cucumber results imported into", execution.get("key"))


if __name__ == "__main__":
    main(*sys.argv[1:4])
