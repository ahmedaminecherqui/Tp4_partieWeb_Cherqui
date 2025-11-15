// ========== GESTION DU STREAMING ==========
var streamingResponse = "";

function handleStreamingMessage(message) {
    console.log("Message streaming:", message);

    if (message === "__COMPLETE__") {
        console.log("Streaming terminé");
        document.getElementById("streamingArea").innerHTML =
            "<span style='color:green;font-weight:bold'> Réponse complète reçue</span>";

        document.getElementById("form:reponse").value = streamingResponse;

        setTimeout(function() {
            location.reload();
        }, 1000);
        return;
    }

    if (message.startsWith("__ERROR__")) {
        document.getElementById("streamingArea").innerHTML =
            "<span style='color:red;font-weight:bold'>❌ " + message.substring(10) + "</span>";
        return;
    }

    streamingResponse += message;
    document.getElementById("streamingArea").textContent = streamingResponse;

    var area = document.getElementById("streamingArea");
    area.scrollTop = area.scrollHeight;
}

function onWebSocketOpen() {
    console.log("WebSocket ouvert");
    streamingResponse = "";
    document.getElementById("streamingArea").textContent = "⏳ En attente de la réponse...";
}

function onWebSocketClose() {
    console.log("WebSocket fermé");
}

function copyToClipboard(elementId) {
    var fullId = "form:" + elementId;
    var element = document.getElementById(fullId);
    if (element) {
        element.select();
        document.execCommand('copy');
        alert('Copié dans le presse-papier !');
    }
}

function toutEffacer() {
    document.getElementById("form:question").value = "";
    document.getElementById("form:reponse").value = "";
    streamingResponse = "";
    var area = document.getElementById("streamingArea");
    if (area) {
        area.textContent = "";
    }
}