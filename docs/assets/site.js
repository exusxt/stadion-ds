const preview = document.querySelector("dialog");
const expand = document.querySelector("#expand");
if (typeof preview.showModal === "function") {
  expand.addEventListener("click", event => {
    event.preventDefault();
    preview.showModal();
  });
  preview.addEventListener("click", event => {
    if (event.target !== preview.querySelector("img")) preview.close();
  });
}
function openSetup() {
  if (location.hash === "#setup") document.querySelector("#setup").open = true;
}
window.addEventListener("hashchange", openSetup);
document.querySelector('a[href="#setup"]').addEventListener("click", () => {
  document.querySelector("#setup").open = true;
});
openSetup();
