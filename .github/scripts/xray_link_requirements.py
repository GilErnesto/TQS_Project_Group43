"""Marks the JUnit tests with the story they test, so Xray links each Test to it.

Xray Cloud reads a "requirement" property (or "requirements", comma separated) inside a testcase and adds the
"is tested by" link. Which test class belongs to which story is kept in .github/xray-requirements.json, as patterns
on the class name without the package prefix. A class may serve several stories.

Usage: xray_link_requirements.py <junit.xml> <mapping.json>
Rewrites the JUnit file in place.
"""

import json
import re
import sys
import xml.etree.ElementTree as ET

PREFIX= "pt.ua.tqs.penedomove."


def stories_of(classname, rules):
    short= classname.removeprefix(PREFIX)
    return [rule["story"] for rule in rules if any(re.match(pattern, short) for pattern in rule["classes"])]


def main(junit_file, mapping_file):
    with open(mapping_file, encoding="utf-8") as mapping:
        rules= json.load(mapping)
    tree= ET.parse(junit_file)
    per_story= {rule["story"]: 0 for rule in rules}
    unmapped= set()
    for case in tree.getroot().iter("testcase"):
        classname= case.get("classname", "")
        stories= stories_of(classname, rules)
        if not stories:
            unmapped.add(classname)
            continue
        name= "requirement" if len(stories) == 1 else "requirements"
        properties= ET.Element("properties")
        ET.SubElement(properties, "property", name=name, value=",".join(stories))
        case.insert(0, properties)
        for story in stories:
            per_story[story]+= 1
    tree.write(junit_file, encoding="utf-8", xml_declaration=True)

    print(sum(per_story.values()), "test links added:", ", ".join(f"{s}={n}" for s, n in sorted(per_story.items())))
    print(len(unmapped), "test classes without a story")
    for story, count in sorted(per_story.items()):
        if count == 0:
            print(f"::warning::No test found for {story}; check .github/xray-requirements.json")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
