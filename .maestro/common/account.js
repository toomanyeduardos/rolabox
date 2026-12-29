// The QA account's synced data in Firestore, for the account flows. Run by reset-account.yaml, wait-for-sync.yaml
// and wait-for-progress.yaml, through account.sh, which gives it the account and the debug app's ids as MAESTRO_QA_* variables (README, "Account
// flows"). ACTION says what it does:
//
//   reset   deletes the preferences, podcast follows, episode orders and episode progress under users/{uid}, so a flow
//           starts from the state of a new account
//   wait    waits until the synced preference FIELD has the value VALUE, as the app writes it: a flow can't clear the
//           app before its change has reached Firestore, or the change is lost
//   wait-for-progress   waits, the same way, until an episode's position past its start is there
//
// It signs in as the QA account itself, through the same REST APIs the Firebase SDK calls, and the security rules let
// an owner read and delete their own documents, so it needs no admin key. Each request carries an App Check token,
// exchanged for the fixed debug secret, so it still works once App Check is enforced. It prints no value, token or id.
//
// A new kind of synced data under users/{uid} is added to `collections` below, or flows find it left from a run before.

// Every account flow starts with reset-account.yaml, so a flow run without account.sh stops here, before it signs in.
if (typeof MAESTRO_QA_EMAIL === 'undefined' || typeof MAESTRO_QA_APP_CHECK_SECRET === 'undefined') {
    throw new Error('account.js: no QA account. Account flows run through .maestro/account.sh (README, "Account flows")');
}

var collections = ['podcastFollows', 'podcastEpisodeOrders', 'podcastProgress'];
var preferences = 'settings/preferences';

// How long `wait` waits for the app's write: a try about every second.
var waitTries = 60;

var firestore = 'https://firestore.googleapis.com/v1/projects/' + MAESTRO_QA_PROJECT_ID + '/databases/(default)/documents';

// The response, or an error that names the step, the HTTP status and Firebase's own reason: never the request. A status
// in `allowed` is returned instead of thrown.
function call(step, method, url, headers, body, allowed) {
    var options = { method: method, headers: headers };
    if (body !== undefined) {
        options.body = JSON.stringify(body);
        options.headers['Content-Type'] = 'application/json';
    }
    var response = http.request(url, options);
    if (allowed && allowed.indexOf(response.status) >= 0) return { status: response.status };
    if (response.status < 200 || response.status >= 300) {
        var reason = '';
        try {
            reason = json(response.body).error.message;
        } catch (e) {
            reason = 'no reason given';
        }
        throw new Error('account.js: ' + step + ' failed: HTTP ' + response.status + ', ' + reason);
    }
    return response.body ? json(response.body) : {};
}

// The script can't sleep, so it waits by watching the clock.
function pause(milliseconds) {
    var until = Date.now() + milliseconds;
    while (Date.now() < until) {}
}

var appCheck = call(
    'App Check (is rolabox.qa.appCheckDebugSecret registered for the .debug app in the Firebase console?)',
    'POST',
    'https://firebaseappcheck.googleapis.com/v1/projects/' + MAESTRO_QA_PROJECT_ID + '/apps/' + MAESTRO_QA_APP_ID +
        ':exchangeDebugToken?key=' + MAESTRO_QA_API_KEY,
    {},
    { debug_token: MAESTRO_QA_APP_CHECK_SECRET }
).token;

var account = call(
    'signing in as the QA account',
    'POST',
    'https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=' + MAESTRO_QA_API_KEY,
    { 'X-Firebase-AppCheck': appCheck },
    { email: MAESTRO_QA_EMAIL, password: MAESTRO_QA_PASSWORD, returnSecureToken: true }
);

var headers = { 'Authorization': 'Bearer ' + account.idToken, 'X-Firebase-AppCheck': appCheck };
var user = firestore + '/users/' + account.localId;

function reset() {
    var deleted = 0;
    function remove(url) {
        call('deleting a document', 'DELETE', url, headers);
        deleted++;
    }
    for (var i = 0; i < collections.length; i++) {
        var pageToken = '';
        do {
            var page = call(
                'listing ' + collections[i],
                'GET',
                user + '/' + collections[i] + '?pageSize=300&mask.fieldPaths=updatedAt' +
                    (pageToken ? '&pageToken=' + encodeURIComponent(pageToken) : ''),
                headers
            );
            var found = page.documents || [];
            for (var j = 0; j < found.length; j++) remove('https://firestore.googleapis.com/v1/' + found[j].name);
            pageToken = page.nextPageToken || '';
        } while (pageToken);
    }
    // Deleting a document that isn't there succeeds, so this counts whether or not it was there.
    remove(user + '/' + preferences);
    console.log('account.js: deleted ' + deleted + ' documents, the QA account has no synced data now');
}

// A synced preference is a map, { value, updatedAt } (firebase/firestore.rules).
function syncedValue() {
    var document = call('reading the preferences', 'GET', user + '/' + preferences, headers, undefined, [404]);
    var field = document.fields && document.fields[FIELD];
    return field ? field.mapValue.fields.value.stringValue : undefined;
}

function wait() {
    if (typeof FIELD === 'undefined' || typeof VALUE === 'undefined') {
        throw new Error('account.js: wait needs FIELD and VALUE');
    }
    for (var tries = 1; tries <= waitTries; tries++) {
        if (syncedValue() === VALUE) {
            console.log('account.js: ' + FIELD + ' is ' + VALUE + ' in Firestore, after ' + tries + ' tries');
            return;
        }
        pause(1000);
    }
    throw new Error('account.js: ' + FIELD + ' still isn\'t ' + VALUE + ' in Firestore after ' + waitTries + ' tries');
}

// An episode's progress has its position as a map, { value, updatedAt }, in milliseconds (firebase/firestore.rules).
function waitForProgress() {
    for (var tries = 1; tries <= waitTries; tries++) {
        var page = call('listing podcastProgress', 'GET', user + '/podcastProgress?pageSize=10', headers);
        var found = page.documents || [];
        for (var i = 0; i < found.length; i++) {
            if (Number(found[i].fields.position.mapValue.fields.value.integerValue) > 0) {
                console.log('account.js: an episode\'s position is in Firestore, after ' + tries + ' tries');
                return;
            }
        }
        pause(1000);
    }
    throw new Error('account.js: no episode\'s position is in Firestore after ' + waitTries + ' tries');
}

if (ACTION === 'reset') reset();
else if (ACTION === 'wait') wait();
else if (ACTION === 'wait-for-progress') waitForProgress();
else throw new Error('account.js: ACTION is reset, wait or wait-for-progress');
