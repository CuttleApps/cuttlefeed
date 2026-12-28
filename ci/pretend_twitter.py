"""
x.com, just real enough for ci/smoke.py: a page that signs you in with a cookie, asks for its data the way the
real website does (GraphQL answers the app listens in on) and has the buttons the app presses. Everyone on it is made up.
"""
import json
import time
from urllib.parse import parse_qs, urlparse

HOSTS = ("x.com", "pbs.twimg.com")
VIEWER = ("1", "cuttle_tess", "Tess Tester")
SAM = ("2", "sam_sepia", "Sam Sepia")
KIM = ("3", "kimkelp", "Kim Kelp")
notices_seen = []


def user(who):
    return {"__typename": "User", "rest_id": who[0], "core": {"name": who[2], "screen_name": who[1]},
            "avatar": {"image_url": f"https://pbs.twimg.com/profile_images/{who[0]}/a_normal.png"},
            "relationship_perspectives": {"following": who != VIEWER, "followed_by": who == SAM},
            "profile_bio": {"description": f"All about {who[2]}"}, "relationship_counts": {"followers": 120, "following": 80}, "tweet_counts": {"tweets": 345}}


def when(minutes):
    return time.strftime("%a %b %d %H:%M:%S +0000 %Y", time.gmtime(time.time() - minutes * 60))


def tweet(n, who, text, minutes, picture=False, **more):
    legacy = {"id_str": str(n), "full_text": text, "created_at": when(minutes), "favorite_count": 40 + n % 50, "retweet_count": 6, "reply_count": 3, "quote_count": 0,
              "favorited": False, "retweeted": False, "entities": {"hashtags": [{"text": w[1:]} for w in text.split() if w.startswith("#")], "urls": [], "user_mentions": []}, **more}
    if picture:
        legacy["extended_entities"] = {"media": [{"type": "photo", "url": "https://t.co/p", "media_url_https": f"https://pbs.twimg.com/media/{n}.png", "ext_alt_text": "A blue picture", "original_info": {"width": 1200, "height": 630}}]}
    return {"__typename": "Tweet", "rest_id": str(n), "core": {"user_results": {"result": user(who)}}, "legacy": legacy}


def entry(t):
    return {"entryId": f"tweet-{t['rest_id']}", "content": {"itemContent": {"tweet_results": {"result": t}}}}


def timeline(tweets, cursor=None):
    entries = [entry(t) for t in tweets]
    if cursor:
        entries.append({"entryId": "cursor-bottom", "content": {"cursorType": "Bottom", "value": cursor}})
    return {"data": {"home": {"home_timeline_urt": {"instructions": [{"type": "TimelineAddEntries", "entries": entries}]}}}}


def foryou():
    return [tweet(101, SAM, "The tide pools are full of cuttlefish this morning #cuttlefish", 12, picture=True), tweet(102, KIM, "Picked for you on Twitter", 25)] + [
        tweet(110 + n, KIM if n % 2 else SAM, f"Something else worth reading, number {n + 1}", 40 + n) for n in range(6)]


def following(page):
    return [tweet(200 + page * 10 + n, SAM if n % 2 else KIM, f"From someone you follow, {page * 8 + n + 1}", 3 + page * 80 + n * 9) for n in range(8)]


def notice(n, icon, text, people, about=None):
    return {"entryId": f"notification-{n}", "content": {"itemContent": {"itemType": "TimelineNotification", "id": f"n{n}", "notification_icon": icon, "rich_message": {"text": text},
            "timestamp_ms": time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime(time.time() - n * 900)),
            "template": {"__typename": "TimelineNotificationAggregateUserActions", "from_users": [{"user_results": {"result": user(p)}} for p in people],
                         "target_objects": [{"tweet_results": {"result": about}}] if about else []}}}}


def graphql(name, page):
    mine = tweet(301, VIEWER, "My own post on Twitter", 200)
    if name == "HomeTimeline":
        return timeline(foryou(), "more-1") if page == 0 else timeline([tweet(150 + page, SAM, f"Further down, page {page}", 300 + page)])
    if name == "HomeLatestTimeline":
        return timeline(following(page), f"more-{page + 1}" if page < 3 else None)
    if name == "SearchTimeline":
        return timeline([tweet(401, KIM, "Found this by searching #cuttlefish", 60)])
    if name == "UserTweets":
        return timeline([tweet(301, VIEWER, "My own post on Twitter", 200), tweet(302, VIEWER, "Another one of mine", 900)])
    if name == "NotificationsTimeline":
        notices_seen.append(True)
        return {"data": {"viewer_v2": {"user_results": {"result": {"notification_timeline": {"timeline": {"instructions": [{"type": "TimelineAddEntries", "entries": [
            notice(1, "heart_icon", "Sam Sepia and Kim Kelp liked your post", [SAM, KIM], mine),
            entry(tweet(501, KIM, "@cuttle_tess what a lovely photo", 20, in_reply_to_status_id_str="301", in_reply_to_screen_name="cuttle_tess")),
            notice(3, "person_icon", "Sam Sepia followed you", [SAM])]}]}}}}}}}
    return {}


PAGE = r"""<!doctype html><html><head><meta name="viewport" content="width=device-width"><title>X</title>
<style>body{margin:0;background:#000;color:#fff;font:18px sans-serif}button{font-size:18px;margin:4px}#in{position:fixed;inset:0;width:100%;font-size:30px}article{min-height:200px;border-bottom:1px solid #444}</style></head><body><div id="root"></div>
<script>
const root = document.getElementById('root'); let page = 0, busy = false, op = '';
const ask = (path, how) => new Promise((done) => { const x = new XMLHttpRequest(); x.open(how || 'GET', path); x.onload = () => { let j = {}; try { j = JSON.parse(x.responseText) } catch (e) {} done(j) }; x.send() });
const graphql = (name, more) => ask('/i/api/graphql/abc123/' + name + '?' + (more || ''));
function post(id, handle) {
  const a = document.createElement('article');
  a.innerHTML = '<a href="/' + handle + '/status/' + id + '"><time>now</time></a>';
  const b = document.createElement('button'); b.dataset.testid = 'like'; b.textContent = 'Like';
  b.onclick = () => { ask('/pressed/' + b.dataset.testid + '/' + id, 'POST'); b.dataset.testid = b.dataset.testid === 'like' ? 'unlike' : 'like' };
  a.append(b); root.append(a);
}
async function list(name, from) {
  op = name; const r = await graphql(name, 'page=' + from);
  JSON.stringify(r, (k, v) => { if (v && v.__typename === 'Tweet') post(v.rest_id, v.core.user_results.result.core.screen_name); return v });
}
async function home(name) {
  page = 0; root.innerHTML = '';
  for (const t of ['For you', 'Following']) {
    const b = document.createElement('button'); b.setAttribute('role', 'tab'); b.innerText = t;
    b.setAttribute('aria-selected', String((t === 'Following') === (name === 'HomeLatestTimeline')));
    b.onclick = () => home(t === 'Following' ? 'HomeLatestTimeline' : 'HomeTimeline'); root.append(b);
  }
  await list(name, 0);
}
async function show() {
  const p = location.pathname; root.innerHTML = ''; op = '';
  if (!document.cookie.includes('auth_token=')) {
    root.innerHTML = '<button id="in">Pretend sign in</button>';
    document.getElementById('in').onclick = () => { document.cookie = 'auth_token=pretend; Domain=.x.com; Path=/; Secure; Max-Age=86400'; location.href = '/home' };
    return;
  }
  ask('/i/api/1.1/account/settings.json'); ask('/i/api/2/badge_count/badge_count.json');
  if (p === '/home' || p === '/') return home('HomeTimeline');
  if (p === '/search') return list('SearchTimeline', 0);
  if (p === '/notifications') return list('NotificationsTimeline', 0);
  if (p.startsWith('/intent/post')) {
    const b = document.createElement('button'); b.dataset.testid = 'tweetButton'; b.textContent = 'Post';
    b.onclick = () => ask('/posted' + location.search, 'POST'); return root.append(b);
  }
  const s = p.match(/\/status\/(\d+)/);
  if (s) { op = ''; await graphql('TweetDetail', 'id=' + s[1]); return post(s[1], 'i') }
  await graphql('UserByScreenName', 'who=' + p.split('/')[1]); await list('UserTweets', 0);
}
addEventListener('popstate', show);
addEventListener('scroll', async () => { if (busy || !op.startsWith('Home') || innerHeight + scrollY < document.body.scrollHeight - 50) return; busy = true; await list(op, ++page); busy = false });
show();
</script></body></html>"""


def answer(handler, method, base_picture):
    """Answers for x.com and its pictures; the app and the page each ask for their part."""
    url = urlparse(handler.path)
    query = {k: v[0] for k, v in parse_qs(url.query).items()}
    if handler.headers["Host"] == "pbs.twimg.com":
        return handler.answer(base_picture(1200, 630) if url.path.startswith("/media/") else base_picture(200, 200), kind="image/png")
    if url.path.endswith("/account/settings.json"):
        return handler.answer({"screen_name": VIEWER[1]})
    if url.path.endswith("/badge_count.json"):
        return handler.answer({"ntab_unread_count": 0 if notices_seen else 2})
    if url.path == "/posted":
        return handler.answer({})
    if url.path.startswith("/pressed/"):
        return handler.answer({})
    if url.path.startswith("/i/api/graphql/"):
        name = url.path.rsplit("/", 1)[1]
        if name == "UserByScreenName":
            who = next((w for w in (VIEWER, SAM, KIM) if w[1].lower() == query.get("who", "").lower()), None)
            return handler.answer({"data": {"user": {"result": user(who)}}} if who else {"data": {}})
        if name == "TweetDetail":
            n = int(query["id"])
            focus = next((t for t in foryou() + [t for page in range(4) for t in following(page)] if t["rest_id"] == str(n)), None) or tweet(n, VIEWER, "My own post on Twitter", 200)
            reply = tweet(900, KIM, "A reply on Twitter", 5, in_reply_to_status_id_str=str(n))
            page = timeline([focus])
            page["data"]["home"]["home_timeline_urt"]["instructions"][0]["entries"].append({"entryId": "conversationthread-900", "content": {"items": [{"item": {"itemContent": {"tweet_results": {"result": reply}}}}]}})
            return handler.answer(page)
        return handler.answer(json.dumps(graphql(name, int(query.get("page", 0)))))
    return handler.answer(PAGE, kind="text/html; charset=utf-8")
