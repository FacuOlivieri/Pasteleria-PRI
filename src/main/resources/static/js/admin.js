/* =========================================================================
   admin.js - the two bits of the admin panel that need the browser: growing
   the image list on the product form, and confirming a delete.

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
        var addBtn = document.querySelector('[data-image-add]');

        if (!container || !addBtn) {
            return;
        }

        addBtn.addEventListener('click', function () {
            var template = container.querySelector('.admin-images__row');
            if (!template) {
                return;
            }

            var row = template.cloneNode(true);
            var input = row.querySelector('input');
            input.value = '';
            input.removeAttribute('id');

            container.appendChild(row);
            renumber(container);
            input.focus();
        });

        // Delegated: rows created after load need this too, and one listener on
        // the container covers them without rewiring anything.
        container.addEventListener('click', function (event) {
            var button = event.target.closest('[data-image-remove]');
            if (!button) {
                return;
            }

            var rows = container.querySelectorAll('.admin-images__row');
            if (rows.length === 1) {
                // Never remove the last one, or the form loses the field entirely
                // and there is no way to add an image back without reloading.
                rows[0].querySelector('input').value = '';
                return;
            }

            button.closest('.admin-images__row').remove();
            renumber(container);
        });
    }

    /**
     * Spring binds these by index: imagesDTO[0], imagesDTO[1], ... Removing a row
     * from the middle would leave a gap, so every name is rewritten after any
     * change and the list arrives contiguous.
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
