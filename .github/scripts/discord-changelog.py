"""Posts a release to the Edovia Discord changelog: its CHANGELOG.md section and its commits.

Usage: discord-changelog.py "<name>" <color> <tag>
Reads the webhook from DISCORD_CHANGELOG_WEBHOOK. DRY_RUN=1 prints the post instead.
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

LIMIT = 4000  # a little under what Discord allows in an embed
HEADINGS = {'Added': '🆕 New', 'Changed': '✨ Improved', 'Fixed': '🔧 Fixed', 'Removed': '🗑️ Removed', 'Security': '🔒 Security'}


def git(*args):
    return subprocess.check_output(['git', *args], text=True).strip()


def section(version):
    with open('CHANGELOG.md', encoding='utf-8') as file:
        text = file.read()
    found = re.search(r'^## \[' + re.escape(version) + r'\] - (\d{4}-\d{2}-\d{2})\n(.*?)(?=^## \[|^\[[^\]]+\]: |\Z)', text, re.M | re.S)
    if not found:
        sys.exit(f'CHANGELOG.md has no section for {version}')
    return found[1], found[2].strip()


def commits(tag):
    tags = [t for t in git('tag', '--merged', tag, '--sort=v:refname').split() if re.fullmatch(r'v\d+\.\d+\.\d+', t)]
    earlier = tags[:tags.index(tag)]
    log = git('log', '--reverse', '--first-parent', '--format=%H|%s', f'{earlier[-1]}..{tag}' if earlier else tag)
    return [(sha, re.sub(r' \(#\d+\)$', '', subject)) for sha, subject in (line.split('|', 1) for line in log.splitlines())]


def build(name, color, tag):
    version = tag.removeprefix('v')
    date, body = section(version)
    log = commits(tag)
    repo = 'https://github.com/' + os.environ['GITHUB_REPOSITORY']

    # The commit that names the version, "What changed (0.7.0)", gives the title.
    named = [s.replace(f' ({version})', '') for _, s in log if f'({version})' in s]
    title = f'{name} {version}' + (f': {named[0]}' if named else '')

    body = re.sub(r'^### (.+)$', lambda m: f'**{HEADINGS.get(m[1], m[1])}**', body, flags=re.M)
    links = '\n\n**🔗 Commit' + ('s' if len(log) > 1 else '') + '**'
    for sha, subject in log[-10:]:
        links += f'\n- [`{sha[:7]}`]({repo}/commit/{sha}) {subject[:100]}'

    more = f'\n- [And more in the release notes]({repo}/releases/tag/{tag})'
    if len(body) + len(links) > LIMIT:
        lines = body.splitlines()
        while len('\n'.join(lines)) + len(more) + len(links) > LIMIT or not lines[-1].lstrip().startswith('- '):
            lines.pop()
        body = '\n'.join(lines) + more

    year, month, day = date.split('-')
    months = 'January February March April May June July August September October November December'.split()
    return {
        'embeds': [{
            'title': title[:256],
            'description': body + links,
            'color': int(color, 16),
            'footer': {'text': f'{name} {version} · {months[int(month) - 1]} {int(day)}, {year}'},
        }],
        'allowed_mentions': {'parse': []},
        'flags': 4096,  # no notification
    }


def send(webhook, post):
    request = urllib.request.Request(
        webhook + '?wait=true',
        data=json.dumps(post).encode(),
        headers={'Content-Type': 'application/json', 'User-Agent': 'DiscordBot (changelog, 1.0)'},
    )
    for _ in range(5):
        try:
            urllib.request.urlopen(request, timeout=30).close()
            return
        except urllib.error.HTTPError as error:
            if error.code != 429:
                sys.exit(f'Discord answered {error.code}: {error.read().decode()}')
            time.sleep(float(error.headers.get('Retry-After', 5)) + 1)
    sys.exit('Discord kept asking to slow down')


if __name__ == '__main__':
    post = build(*sys.argv[1:4])
    if os.environ.get('DRY_RUN'):
        print(json.dumps(post, ensure_ascii=False, indent=2))
    elif not os.environ.get('DISCORD_CHANGELOG_WEBHOOK'):
        print('::notice::DISCORD_CHANGELOG_WEBHOOK is not set, so nothing was posted to Discord.')
    else:
        send(os.environ['DISCORD_CHANGELOG_WEBHOOK'], post)
        print('Posted', post['embeds'][0]['title'])
