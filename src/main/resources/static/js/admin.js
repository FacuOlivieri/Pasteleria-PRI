/* =========================================================================
   admin.js - the two bits of the admin panel that need the browser: removing
   a row from the image list on the product form, and confirming a delete.

   Loaded only by the admin templates, not from the shared layout scripts
   fragment - no reason to ship it to every shopper.
   ========================================================================= */

(function () {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
        setUpImageRows();
        setUpDeleteConfirm();
    });

    /* --------------------------- image rows ----------------------------- */

    function setUpImageRows() {
        var container = document.querySelector('[data-image-rows]');
        var fileInput = document.querySelector('.admin-images__upload-input');

        // Files picked but not yet saved. Kept here (not read back off the
        // input) because a second trip through the file dialog replaces the
        // input's whole FileList - without this array, picking a second photo
        // would silently drop the first one instead of adding to it.
        var stagedFiles = [];

        if (!container) {
            return;
        }

        if (fileInput) {
            fileInput.addEventListener('change', function () {
                Array.prototype.forEach.call(fileInput.files, function (file) {
                    stagedFiles.push(file);
                });
                syncFileInput();
                renderPreviews();
            });
        }

        // One handler for both kinds of row: an already-saved image (remove
        // the row) and a just-picked file waiting to be saved (also drop it
        // from stagedFiles, or it would still upload after "removal").
        container.addEventListener('click', function (event) {
            var button = event.target.closest('[data-image-remove]');
            if (!button) {
                return;
            }

            var row = button.closest('.admin-images__row');

            if (row.hasAttribute('data-new-file')) {
                var previewRows = Array.prototype.slice.call(container.querySelectorAll('[data-new-file]'));
                stagedFiles.splice(previewRows.indexOf(row), 1);
                syncFileInput();
                renderPreviews();
                return;
            }

            row.remove();
            renumber(container);
        });

        function syncFileInput() {
            if (!fileInput) {
                return;
            }
            // The only way to hand the browser a FileList it will accept back
            // on the same <input> is to rebuild one through DataTransfer.
            var dataTransfer = new DataTransfer();
            stagedFiles.forEach(function (file) {
                dataTransfer.items.add(file);
            });
            fileInput.files = dataTransfer.files;
        }

        function renderPreviews() {
            Array.prototype.forEach.call(container.querySelectorAll('[data-new-file]'), function (row) {
                var img = row.querySelector('img');
                if (img) {
                    URL.revokeObjectURL(img.src);
                }
                row.remove();
            });

            stagedFiles.forEach(function (file) {
                container.appendChild(buildPreviewRow(file));
            });
        }
    }

    /** A row for a file picked in this session, previewed via an object URL - it has no imagesDTO entry yet, only a place in the file input's own FileList. */
    function buildPreviewRow(file) {
        var row = document.createElement('div');
        row.className = 'admin-images__row';
        row.setAttribute('data-new-file', '');

        var img = document.createElement('img');
        img.className = 'admin-images__thumb';
        img.alt = '';
        img.src = URL.createObjectURL(file);

        var name = document.createElement('span');
        name.className = 'admin-images__name';
        name.textContent = file.name;

        var removeBtn = document.createElement('button');
        removeBtn.type = 'button';
        removeBtn.className = 'btn btn--ghost';
        removeBtn.setAttribute('data-image-remove', '');
        removeBtn.setAttribute('aria-label', 'Quitar esta imagen');
        removeBtn.innerHTML = '&times;';

        row.appendChild(img);
        row.appendChild(name);
        row.appendChild(removeBtn);
        return row;
    }

    /**
     * Spring binds these by index: imagesDTO[0], imagesDTO[1], ... Removing a row
     * from the middle would leave a gap, so every name is rewritten after any
     * change and the list arrives contiguous. Preview rows for staged files have
     * no such input, so they are untouched by this.
     */
    function renumber(container) {
        var inputs = container.querySelectorAll('.admin-images__row input');

        Array.prototype.forEach.call(inputs, function (input, index) {
            input.name = 'imagesDTO[' + index + ']';
        });
    }

    /* ------------------------- delete confirm --------------------------- */

    function setUpDeleteConfirm() {
        var forms = document.querySelectorAll('form[data-confirm]');

        Array.prototype.forEach.call(forms, function (form) {
            form.addEventListener('submit', function (event) {
                if (!window.confirm(form.getAttribute('data-confirm'))) {
                    event.preventDefault();
                }
            });
        });
    }
})();
